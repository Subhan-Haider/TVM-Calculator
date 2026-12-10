import assert from 'node:assert/strict';
import test from 'node:test';
import {checkExamCredential,hashPin} from './exam.ts';

test('teacher PIN and recovery code both authorize exam resumption', async () => {
  const salt = Array.from(crypto.getRandomValues(new Uint8Array(16)));
  const exam = {
    salt,
    hash: await hashPin('123456',salt),
    recoveryHash: await hashPin('0123456789abcdef',salt),
    attempts: 2,
    unlockAt: 0
  };
  await checkExamCredential(exam,'123456',()=>assert.fail('valid PIN was rejected'));
  await checkExamCredential(exam,'0123456789abcdef',()=>assert.fail('recovery code was rejected'));
  let locked;
  await assert.rejects(checkExamCredential(exam,'000000',next=>{locked=next;}),/Incorrect/);
  assert.equal(locked.attempts,3);
  assert.ok(locked.unlockAt>Date.now());
  await assert.rejects(checkExamCredential(locked,'123456',()=>assert.fail('locked session changed')),/Try again/);
});
