let csrfToken: string | null = null;

export class ApiError extends Error {
  readonly status: number;
  readonly code: string;
  readonly fields?: Record<string, string>;

  constructor(message: string, status: number, code: string, fields?: Record<string, string>) {
    super(message);
    this.name = "ApiError";
    this.status = status;
    this.code = code;
    this.fields = fields;
  }
}

export function setCsrfToken(token: string | null): void {
  csrfToken = token;
}

export function clearCsrfToken(): void {
  csrfToken = null;
}

interface RequestOptions {
  method?: "GET" | "POST" | "PUT" | "PATCH" | "DELETE";
  body?: unknown;
}

async function request<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const method = options.method ?? "GET";
  const headers: Record<string, string> = { Accept: "application/json" };
  if (options.body !== undefined) {
    headers["Content-Type"] = "application/json";
  }
  if (method !== "GET" && csrfToken) {
    headers["X-CSRF-Token"] = csrfToken;
  }

  let response: Response;
  try {
    response = await fetch(`/api/v1${path}`, {
      method,
      headers,
      credentials: "same-origin",
      body: options.body === undefined ? undefined : JSON.stringify(options.body),
    });
  } catch {
    throw new ApiError("Tidak dapat menghubungi server SMMS.", 0, "NETWORK_ERROR");
  }

  const raw = await response.text();
  let payload: unknown = null;
  if (raw) {
    try {
      payload = JSON.parse(raw) as unknown;
    } catch {
      payload = null;
    }
  }

  if (!response.ok) {
    if (response.status === 401 && path !== "/auth/session" && path !== "/auth/login" && path !== "/setup" && path !== "/auth/password") {
      window.dispatchEvent(new Event("smms:unauthorized"));
    }
    const envelope = payload as { error?: { code?: string; message?: string; fields?: Record<string, string> } } | null;
    throw new ApiError(
      envelope?.error?.message ?? `Permintaan gagal (HTTP ${response.status}).`,
      response.status,
      envelope?.error?.code ?? "HTTP_ERROR",
      envelope?.error?.fields,
    );
  }

  if (payload && typeof payload === "object" && "csrfToken" in payload) {
    const token = (payload as { csrfToken?: unknown }).csrfToken;
    if (typeof token === "string" && token) csrfToken = token;
  }

  return payload as T;
}

export function apiGet<T>(path: string): Promise<T> {
  return request<T>(path);
}

export function apiPost<T>(path: string, body?: unknown): Promise<T> {
  return request<T>(path, { method: "POST", body });
}

export function apiPut<T>(path: string, body?: unknown): Promise<T> {
  return request<T>(path, { method: "PUT", body });
}

export function apiPatch<T>(path: string, body?: unknown): Promise<T> {
  return request<T>(path, { method: "PATCH", body });
}

export function apiDelete<T = void>(path: string): Promise<T> {
  return request<T>(path, { method: "DELETE" });
}

export async function apiUploadForm<T>(path: string, form: FormData): Promise<T> {
  const headers: Record<string, string> = { Accept: "application/json" };
  if (csrfToken) headers["X-CSRF-Token"] = csrfToken;

  let response: Response;
  try {
    response = await fetch(`/api/v1${path}`, {
      method: "POST",
      headers,
      credentials: "same-origin",
      body: form,
    });
  } catch {
    throw new ApiError("Tidak dapat menghubungi server SMMS.", 0, "NETWORK_ERROR");
  }

  const raw = await response.text();
  let payload: unknown = null;
  if (raw) {
    try {
      payload = JSON.parse(raw) as unknown;
    } catch {
      payload = null;
    }
  }
  if (!response.ok) {
    if (response.status === 401) {
      window.dispatchEvent(new Event("smms:unauthorized"));
    }
    const envelope = payload as { error?: { code?: string; message?: string; fields?: Record<string, string> } } | null;
    throw new ApiError(
      envelope?.error?.message ?? `Upload gagal (HTTP ${response.status}).`,
      response.status,
      envelope?.error?.code ?? "HTTP_ERROR",
      envelope?.error?.fields,
    );
  }
  const data = payload as T & { csrfToken?: unknown };
  if (data && typeof data === "object" && typeof data.csrfToken === "string") {
    csrfToken = data.csrfToken;
  }
  return payload as T;
}

export async function apiUpload<T>(path: string, file: File): Promise<T> {
  const form = new FormData();
  form.append("file", file, file.name);
  return apiUploadForm<T>(path, form);
}

export function errorMessage(error: unknown): string {
  if (error instanceof ApiError) {
    if (error.code === "UNAUTHORIZED") return "Sesi berakhir. Silakan login kembali.";
    return error.message;
  }
  if (error instanceof Error) return error.message;
  return "Terjadi kesalahan.";
}
