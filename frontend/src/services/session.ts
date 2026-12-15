import type { AuthResponse, User } from '@/types';

export const accessKey = 'access_token';
const userKey = 'auth_user';

export function clearSession() {
  localStorage.removeItem(accessKey);
  localStorage.removeItem(userKey);
  localStorage.removeItem('refresh_token');
}

export function saveSession({ token, id, username }: AuthResponse): User {
  const user = { id, username };
  localStorage.setItem(userKey, JSON.stringify(user));
  localStorage.setItem(accessKey, token);
  return user;
}

export function readSession(): User | null {
  // Older clients stored a refresh token but never used it.
  localStorage.removeItem('refresh_token');
  const raw = localStorage.getItem(userKey);
  const token = localStorage.getItem(accessKey);
  if (raw && token) {
    try {
      const user = JSON.parse(raw);
      if (Number.isSafeInteger(user?.id) && user.id > 0 && typeof user.username === 'string' && user.username.trim()) {
        return { id: user.id, username: user.username };
      }
    } catch {
      // A partial storage write must not leave a logged-in session.
    }
  }
  clearSession();
  return null;
}
