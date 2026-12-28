const BASE = '/api/v1';

export class ApiError extends Error {
  constructor(readonly status: number, readonly code: string, message: string) {
    super(message);
  }
}

async function request<T>(method: string, path: string, body?: BodyInit, headers: Record<string, string> = {}): Promise<T> {
  let response: Response;
  try {
    response = await fetch(BASE + path, { method, body, headers });
  } catch {
    throw new ApiError(0, 'NETWORK', 'Cannot reach the server. Check your connection and try again.');
  }
  // nginx refuses a very large file itself, before it reaches the application.
  if (response.status === 413) throw new ApiError(413, 'INVALID_REQUEST', 'The file is too large.');
  const reply = await response.json().catch(() => null);
  if (response.status === 429 && !reply) {
    throw new ApiError(429, 'TOO_MANY_ATTEMPTS', 'Too many attempts. Wait a minute and try again.');
  }
  if (!response.ok) {
    throw new ApiError(response.status, reply?.code ?? 'UNKNOWN', reply?.msg ?? 'The server is not responding properly.');
  }
  return reply.data as T;
}

function readCsrfToken(): string | undefined {
  return document.cookie.split('; ').find((cookie) => cookie.startsWith('XSRF-TOKEN='))?.slice('XSRF-TOKEN='.length);
}

/** Every write echoes the CSRF cookie in a header, which another website cannot do. */
async function csrfHeader(): Promise<Record<string, string>> {
  if (!readCsrfToken()) {
    await get('/auth/me').catch(() => undefined); // any read makes the server set the cookie
  }
  return { 'X-XSRF-TOKEN': readCsrfToken() ?? '' };
}

export function get<T>(path: string): Promise<T> {
  return request<T>('GET', path);
}

async function sendJson<T>(method: string, path: string, body: unknown, headers: Record<string, string> = {}): Promise<T> {
  return request<T>(method, path, JSON.stringify(body), {
    'Content-Type': 'application/json',
    ...(await csrfHeader()),
    ...headers,
  });
}

export function post<T>(path: string, body: unknown = {}, headers?: Record<string, string>): Promise<T> {
  return sendJson<T>('POST', path, body, headers);
}

export function put<T>(path: string, body: unknown): Promise<T> {
  return sendJson<T>('PUT', path, body);
}

/** Sends one file. The browser writes the multipart content type itself, because it contains a boundary. */
export async function upload<T>(path: string, file: File): Promise<T> {
  const form = new FormData();
  form.append('file', file);
  return request<T>('PUT', path, form, await csrfHeader());
}

/** Spring Security's login filter reads form fields, not JSON. */
export async function login<T>(email: string, password: string): Promise<T> {
  return request<T>('POST', '/auth/login', new URLSearchParams({ email, password }), await csrfHeader());
}

/** Works on plain HTTP too, unlike crypto.randomUUID. */
export function newIdempotencyKey(): string {
  return Array.from(crypto.getRandomValues(new Uint8Array(16)), (byte) => byte.toString(16).padStart(2, '0')).join('');
}
