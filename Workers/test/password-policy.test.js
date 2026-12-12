import test from "node:test";
import assert from "node:assert/strict";
import { isValidPasswordLength, MIN_PASSWORD_LENGTH, MAX_PASSWORD_LENGTH } from "../src/password-policy.js";

test("password must be longer than eight characters", () => {
  assert.equal(MIN_PASSWORD_LENGTH, 9);
  assert.equal(isValidPasswordLength("short123"), false);
  assert.equal(isValidPasswordLength("lowercase"), true);
});

test("lowercase-only and digit-only passwords are accepted by the length policy", () => {
  assert.equal(isValidPasswordLength("alllowercase"), true);
  assert.equal(isValidPasswordLength("123456789"), true);
});

test("password maximum length remains 128 characters", () => {
  assert.equal(isValidPasswordLength("a".repeat(MAX_PASSWORD_LENGTH)), true);
  assert.equal(isValidPasswordLength("a".repeat(MAX_PASSWORD_LENGTH + 1)), false);
  assert.equal(isValidPasswordLength(null), false);
});
