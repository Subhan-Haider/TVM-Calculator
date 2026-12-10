export const fields = {pv:'Present value', pmt:'Payment', fv:'Future value', rate:'Interest rate (%)', n:'Number of periods'};
export const frequencies = {1:'Annual',2:'Semiannual',4:'Quarterly',12:'Monthly',24:'Semimonthly',26:'Biweekly',52:'Weekly',365:'Daily'};
export const defaults = {py:12, cy:12, quote:1, type:'nominal', timing:'end'};
export function finite(value) {
  if (!Number.isFinite(value)) throw Error('The result is outside the supported range.');
  return Object.is(value, -0) ? 0 : value;
}
export function periodic(rate, {py, cy, quote, type}) {
  const decimal = rate / 100;
  const annualLog = type === 'nominal' ? cy * Math.log1p(decimal * quote / cy) : quote * Math.log1p(decimal);
  const result = Math.expm1(annualLog / py);
  if (!Number.isFinite(result) || result <= -1) throw Error('The interest rate must give a periodic rate above −100%.');
  return result;
}
function quoted(rate, {py, cy, quote, type}) {
  const annualLog = Math.log1p(rate) * py;
  return 100 * (type === 'nominal' ? cy * Math.expm1(annualLog / cy) / quote : Math.expm1(annualLog / quote));
}
function factors(r, n, begin) {
  const exponent = n * Math.log1p(r);
  return {growth:Math.exp(exponent), annuity:(r === 0 ? n : Math.expm1(exponent) / r) * (begin ? 1 + r : 1)};
}
export function ratesForCashFlows(pv, pmt, fv, n, begin) {
  const scale = Math.max(Math.abs(pv), Math.abs(pmt), Math.abs(fv));
  if (n <= 0 || scale === 0) return [];
  const objective = log => {
    const r = Math.expm1(log);
    const exponent = n * log;
    const annuity = (r === 0 ? n : -Math.expm1(-Math.abs(exponent)) / (exponent < 0 ? -r : r)) * (begin ? 1 + r : 1);
    return exponent >= 0
      ? pv / scale + pmt / scale * annuity + fv / scale * Math.exp(-exponent)
      : pv / scale * Math.exp(exponent) + pmt / scale * annuity + fv / scale;
  };
  if ([0, 1, -1].every(log => objective(log) === 0)) return [];
  const roots = [];
  const add = log => {
    const rate = Math.expm1(log);
    if (rate > -1 && !roots.some(other => Math.abs(Math.log1p(other) - log) < 1e-7)) roots.push(rate);
  };
  let previous = -32;
  for (let index = 1; index <= 1600; index++) {
    const current = -32 + index * .04;
    const left = objective(previous), right = objective(current);
    if (left === 0) add(previous);
    if (left * right < 0) {
      let low = previous, high = current;
      for (let iteration = 0; iteration < 70; iteration++) {
        const mid = (low + high) / 2;
        const value = objective(mid);
        if (value === 0) { low = high = mid; break; }
        if (Math.sign(value) === Math.sign(left)) low = mid;
        else high = mid;
      }
      add((low + high) / 2);
    }
    previous = current;
  }
  return roots.sort((a,b) => Math.abs(a) - Math.abs(b));
}
export function solve(target, values, config) {
  const input = {...values};
  for (const key of Object.keys(fields)) {
    if (key === target) continue;
    if (input[key] === '' || input[key] == null || !Number.isFinite(Number(input[key]))) throw Error('Enter ' + fields[key] + '.');
    input[key] = Number(input[key]);
  }
  let {pv,pmt,fv,rate,n} = input;
  if (target !== 'n' && n < 0) throw Error('Periods must be zero or greater.');
  const begin = config.timing === 'begin';
  let alternatives = [];
  let value;
  if (target === 'rate') {
    const roots = ratesForCashFlows(pv,pmt,fv,n,begin);
    if (!roots.length) throw Error('No unique interest rate was found for these cash flows.');
    [value,...alternatives] = roots.map(root => quoted(root,config)).filter(Number.isFinite);
  } else {
    const r = periodic(rate,config);
    if (target === 'n') {
      if (r === 0) {
        if (pmt === 0) throw Error('These inputs do not determine a unique number of periods.');
        value = -(pv + fv) / pmt;
      } else {
        const amount = pmt * (begin ? 1 + r : 1);
        const denominator = pv * r + amount;
        if (denominator === 0) throw Error('These inputs do not determine a unique number of periods.');
        value = Math.log1p(-(pv + fv) * r / denominator) / Math.log1p(r);
      }
      if (!Number.isFinite(value) || value < -1e-10) throw Error('No nonnegative period count fits these cash flows.');
      value = Math.max(0,value);
    } else {
      const {growth,annuity} = factors(r,n,begin);
      if (target === 'pmt' && annuity === 0) throw Error('Enter a period count greater than zero to solve for payment.');
      if (target === 'pv') value = -(pmt * annuity + fv) / growth;
      if (target === 'pmt') value = -(pv * growth + fv) / annuity;
      if (target === 'fv') value = -(pv * growth + pmt * annuity);
    }
  }
  input[target] = finite(value);
  const r = periodic(input.rate,config);
  return {target,value:input[target],input,config:{...config},r,alternatives,ear:finite(Math.expm1(config.py * Math.log1p(r))),years:input.n / config.py};
}
export function schedule(result, limit = 12000) {
  const {input:{n,pv,pmt},r,config:{timing}} = result;
  if (Math.ceil(n) > limit) throw Error('Schedules support up to ' + limit + ' periods.');
  const rows = [];
  let balance = pv;
  for (let period = 1; period <= Math.ceil(n); period++) {
    const fraction = Math.min(1,n-period+1);
    // Match the TVM equation's fractional-period annuity factor.
    const payment = pmt * factors(r,fraction,timing === 'begin').annuity /
      (timing === 'begin' ? Math.exp(fraction*Math.log1p(r)) : 1);
    const opening = balance;
    const interest = finite((opening + (timing === 'begin' ? payment : 0)) * Math.expm1(fraction * Math.log1p(r)));
    balance = finite(opening + payment + interest);
    rows.push([period,opening,-payment,-payment-interest,interest,balance]);
  }
  return rows;
}
export function returns({input:{pv,pmt,fv,n},config:{py,timing},r}) {
  if (![pv,pmt,fv].every(Number.isFinite) || fv < 0 ||
      (pmt < 0 ? pv > 0 || !(n > 0) : pv >= 0) || (pmt > 0 && !(n > 0))) {
    return {net:null,total:null,annual:null,method:null};
  }
  const invested = -pv + (pmt < 0 ? -pmt*n : 0);
  const received = fv + (pmt > 0 ? pmt*n : 0);
  const net = received - invested;
  let annual = null;
  let method = null;
  if (n > 0 && received > 0) {
    if (pmt === 0) {
      annual = 100 * Math.expm1((Math.log(received) - Math.log(invested))*py/n);
      method = 'CAGR';
    } else {
      const roots = ratesForCashFlows(pv,pmt,fv,n,timing === 'begin');
      const rate = Number.isFinite(r)
        ? roots.find(root => Math.abs(root-r) <= 1e-8) ?? (roots.length === 1 ? roots[0] : undefined)
        : roots.length === 1 ? roots[0] : undefined;
      if (rate !== undefined) {
        annual = 100 * Math.expm1(Math.log1p(rate)*py);
        method = 'Money-weighted';
      }
    }
  }
  return {net,total:100*(net/invested),annual:Number.isFinite(annual)?annual:null,method};
}
