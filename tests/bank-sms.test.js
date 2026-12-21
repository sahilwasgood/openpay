// Pasted bank SMS is untrusted text, but a useful manual confirmation path
// when the browser cannot read SMS itself. Amount, direction and UTR must be
// extracted conservatively: no amount means no match.
const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const source = fs.readFileSync(path.join(__dirname, '..', 'site', 'webapp.js'), 'utf8');
const START = '// @bank-sms-start';
const END = '// @bank-sms-end';
const from = source.indexOf(START);
const to = source.indexOf(END);

function parseMoney(raw) {
  return Math.round(Number(String(raw).replace(/,/g, '')) * 100);
}

if (from < 0 || to < 0 || to < from) {
  test('bank SMS markers exist in webapp.js', () => {
    assert.fail('missing @bank-sms-start / @bank-sms-end markers');
  });
} else {
  const sandbox = { parseMoney };
  vm.createContext(sandbox);
  vm.runInContext(source.slice(from + START.length, to) + '\nthis.parseBankSms = parseBankSms;', sandbox);
  const parseBankSms = sandbox.parseBankSms;

  test('parses a debit SMS with UTR and balance', () => {
    const got = parseBankSms('Rs 45.50 debited to meera@okhdfcbank. UTR No: 426819842109. Bal Rs 1,420.50');
    assert.equal(got.paise, 4550);
    assert.equal(got.direction, 'sent');
    assert.equal(got.utr, '426819842109');
    assert.equal(got.balancePaise, 142050);
  });

  test('parses a credit SMS', () => {
    const got = parseBankSms('INR 100 credited. Ref 123456789012');
    assert.equal(got.paise, 10000);
    assert.equal(got.direction, 'received');
    assert.equal(got.utr, '123456789012');
  });

  test('returns null amounts for text without a money value', () => {
    const got = parseBankSms('Your OTP is 123456. Do not share it.');
    assert.equal(got.paise, null);
    assert.equal(got.utr, null);
  });
}
