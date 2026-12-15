import { beforeEach, test } from 'node:test';
import assert from 'node:assert/strict';
import { clearSession, readSession, saveSession } from '../src/services/session.ts';

const values = new Map();
Object.defineProperty(globalThis, 'localStorage', {
  value: {
    getItem: key => values.get(key) ?? null,
    setItem: (key, value) => values.set(key, value),
    removeItem: key => values.delete(key),
  },
});

beforeEach(() => values.clear());

test('restores the existing profile and discards the unused refresh token', () => {
  values.set('access_token', 'first');
  values.set('auth_user', JSON.stringify({ id: 1, username: 'admin' }));
  values.set('refresh_token', 'old');
  assert.deepEqual(readSession(), { id: 1, username: 'admin' });
  assert.equal(values.has('refresh_token'), false);
});

test('rejects broken or incomplete sessions', () => {
  for (const raw of ['{', 'null', '{}', '{"id":1,"username":""}']) {
    values.set('access_token', 'first');
    values.set('auth_user', raw);
    assert.equal(readSession(), null);
    assert.equal(values.size, 0);
  }
  values.set('auth_user', '{"id":1,"username":"admin"}');
  assert.equal(readSession(), null);
});

test('switches profiles without keeping the old token', () => {
  saveSession({ id: 1, username: 'admin', token: 'first' });
  saveSession({ id: 2, username: 'partner', token: 'second' });
  assert.deepEqual(readSession(), { id: 2, username: 'partner' });
  assert.equal(values.get('access_token'), 'second');
});

test('logout only clears authentication keys', () => {
  values.set('theme', 'dark');
  saveSession({ id: 1, username: 'admin', token: 'first' });
  clearSession();
  assert.deepEqual([...values], [['theme', 'dark']]);
});
