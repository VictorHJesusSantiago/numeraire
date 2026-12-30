/**
 * A small HTTP router, written rather than imported.
 *
 * Not for the exercise: a router is a hundred lines and the reason to have this one is that it does
 * exactly what a bank's edge needs and nothing else. What it needs, and what a general-purpose
 * router usually leaves to the application:
 *
 * - **Path parameters that cannot be confused with a path.** `/accounts/:id` matched against
 *   `/accounts/../admin` must not resolve; a parameter is one segment and never contains a slash.
 * - **A request identifier on every response**, generated if the caller did not supply one, so that
 *   a customer reporting a problem can be traced through every log the request touched.
 * - **Errors that do not leak.** A stack trace in a response body tells an attacker the framework,
 *   the version and the file layout. The status and a request identifier are what a caller gets;
 *   the detail goes to the log.
 *
 * Routes are matched most-specific-first: a literal segment beats a parameter, so `/accounts/me`
 * and `/accounts/:id` can coexist and `me` is not read as an identifier. A router that matches in
 * declaration order makes that a question of who registered first.
 */

export type Method = "GET" | "POST" | "PUT" | "PATCH" | "DELETE" | "HEAD" | "OPTIONS";

export type RequestContext = {
  readonly method: string;
  readonly path: string;
  readonly params: Readonly<Record<string, string>>;
  readonly query: Readonly<Record<string, string>>;
  readonly headers: Readonly<Record<string, string>>;
  readonly body: unknown;
  readonly requestId: string;
};

export type HttpResponse = {
  readonly status: number;
  readonly body?: unknown;
  readonly headers?: Readonly<Record<string, string>>;
};

export type Handler = (context: RequestContext) => HttpResponse | Promise<HttpResponse>;
export type CsrfTokenValidator = (
  token: string,
  headers: Readonly<Record<string, string>>,
) => boolean;

type Route = {
  readonly method: string;
  readonly segments: readonly string[];
  readonly handler: Handler;
  /** How many segments are literal. Higher is more specific. */
  readonly specificity: number;
};

/** An error a handler can throw to produce a status without leaking anything. */
export class HttpError extends Error {
  readonly status: number;
  readonly code: string;

  constructor(status: number, code: string, message: string) {
    super(message);
    this.name = "HttpError";
    this.status = status;
    this.code = code;
  }

  static badRequest(code: string, message: string): HttpError {
    return new HttpError(400, code, message);
  }

  static unauthorised(message = "authentication is required"): HttpError {
    return new HttpError(401, "UNAUTHORISED", message);
  }

  static forbidden(message = "not permitted"): HttpError {
    return new HttpError(403, "FORBIDDEN", message);
  }

  static notFound(message = "no such resource"): HttpError {
    return new HttpError(404, "NOT_FOUND", message);
  }

  static conflict(code: string, message: string): HttpError {
    return new HttpError(409, code, message);
  }

  static csrfRequired(): HttpError {
    return new HttpError(403, "CSRF_REQUIRED", "a CSRF token is required");
  }
}

export class Router {
  #routes: Route[] = [];
  #nextId = 0;

  add(method: Method, pattern: string, handler: Handler): this {
    const segments = pattern.split("/").filter((segment) => segment !== "");
    const specificity = segments.filter((segment) => !segment.startsWith(":")).length;
    this.#routes.push({ method, segments, handler, specificity });
    // Most specific first, so /accounts/me is not read as an identifier by /accounts/:id.
    this.#routes.sort((left, right) => right.specificity - left.specificity);
    return this;
  }

  get(pattern: string, handler: Handler): this {
    return this.add("GET", pattern, handler);
  }

  post(pattern: string, handler: Handler): this {
    return this.add("POST", pattern, handler);
  }

  put(pattern: string, handler: Handler): this {
    return this.add("PUT", pattern, handler);
  }

  delete(pattern: string, handler: Handler): this {
    return this.add("DELETE", pattern, handler);
  }

  /**
   * Finds the route for a path, and the parameters in it.
   *
   * A parameter matches exactly one segment and never contains a slash, so a traversal attempt
   * arrives as several segments and matches nothing.
   */
  match(
    method: string,
    path: string,
  ): { handler: Handler; params: Record<string, string> } | null {
    const segments = path.split("/").filter((segment) => segment !== "");

    for (const route of this.#routes) {
      if (route.method !== method || route.segments.length !== segments.length) {
        continue;
      }
      const params: Record<string, string> = {};
      let matched = true;

      for (let i = 0; i < route.segments.length; i++) {
        const pattern = route.segments[i] ?? "";
        const actual = segments[i] ?? "";

        if (pattern.startsWith(":")) {
          let decoded: string;
          try {
            decoded = decodeURIComponent(actual);
          } catch {
            // A malformed escape is not a usable path parameter.
            matched = false;
            break;
          }
          // Reject traversal and separators after decoding as well: `%2e%2e`, `%2f` and `%5c`
          // must not turn one encoded segment into a path when a handler uses the value downstream.
          if (
            decoded === "." ||
            decoded === ".." ||
            decoded.includes("/") ||
            decoded.includes("\\")
          ) {
            matched = false;
            break;
          }
          params[pattern.slice(1)] = decoded;
          continue;
        }
        if (pattern !== actual) {
          matched = false;
          break;
        }
      }

      if (matched) {
        return { handler: route.handler, params };
      }
    }
    return null;
  }

  /** Whether any route exists for the path under a different method. */
  allowsOtherMethods(path: string): string[] {
    const segments = path.split("/").filter((segment) => segment !== "");
    const methods: string[] = [];

    for (const route of this.#routes) {
      if (route.segments.length !== segments.length) {
        continue;
      }
      const matches = route.segments.every((pattern, index) =>
        pattern.startsWith(":") ? true : pattern === segments[index],
      );
      if (matches && !methods.includes(route.method)) {
        methods.push(route.method);
      }
    }
    return methods;
  }

  /**
   * Handles a request, turning anything thrown into a response that leaks nothing.
   *
   * A stack trace in a body tells an attacker the framework, the version and the file layout. The
   * caller gets a status, a code and a request identifier; the detail goes to the log.
   */
  async handle(
    request: {
      method: string;
      path: string;
      query?: Record<string, string>;
      headers?: Record<string, string>;
      body?: unknown;
    },
    log: (entry: Record<string, unknown>) => void = () => {},
    validateCsrfToken?: CsrfTokenValidator,
  ): Promise<HttpResponse> {
    const suppliedRequestId = request.headers?.["x-request-id"];
    // Request IDs are echoed in a response header and handed to logs. Restrict size and characters
    // so an untrusted caller cannot inject control characters or oversized log entries.
    const requestId =
      suppliedRequestId !== undefined &&
      suppliedRequestId.length <= 128 &&
      /^[A-Za-z0-9._:-]+$/.test(suppliedRequestId)
        ? suppliedRequestId
        : this.#generateId();
    const withId = (response: HttpResponse): HttpResponse => ({
      ...response,
      headers: {
        "cache-control": "no-store",
        "content-security-policy": "default-src 'none'; frame-ancestors 'none'",
        "referrer-policy": "no-referrer",
        "strict-transport-security": "max-age=31536000; includeSubDomains",
        "x-content-type-options": "nosniff",
        "x-frame-options": "DENY",
        ...(response.headers ?? {}),
        "x-request-id": requestId,
      },
    });

    const stateChanging = ["POST", "PUT", "PATCH", "DELETE"].includes(request.method);
    const hasCookie = Boolean(request.headers?.cookie);
    const csrfToken = request.headers?.["x-csrf-token"];
    const validCsrfToken =
      csrfToken !== undefined &&
      validateCsrfToken?.(csrfToken, request.headers ?? {}) === true;
    if (stateChanging && hasCookie && !validCsrfToken) {
      return withId({ status: 403, body: { code: "CSRF_REQUIRED", requestId } });
    }

    const matched = this.match(request.method, request.path);
    if (matched === null) {
      const others = this.allowsOtherMethods(request.path);
      if (others.length > 0) {
        return withId({
          status: 405,
          body: { code: "METHOD_NOT_ALLOWED", requestId },
          headers: { allow: others.join(", ") },
        });
      }
      return withId({ status: 404, body: { code: "NOT_FOUND", requestId } });
    }

    const context: RequestContext = {
      method: request.method,
      path: request.path,
      params: matched.params,
      query: request.query ?? {},
      headers: request.headers ?? {},
      body: request.body,
      requestId,
    };

    try {
      return withId(await matched.handler(context));
    } catch (error) {
      if (error instanceof HttpError) {
        log({ requestId, status: error.status, code: error.code, message: error.message });
        return withId({
          status: error.status,
          body: { code: error.code, message: error.message, requestId },
        });
      }
      // Anything else is a defect. The caller learns nothing about it beyond the identifier.
      log({
        requestId,
        status: 500,
        error: error instanceof Error ? error.stack : String(error),
      });
      return withId({ status: 500, body: { code: "INTERNAL", requestId } });
    }
  }

  #generateId(): string {
    this.#nextId++;
    return `req_${Date.now().toString(36)}_${this.#nextId.toString(36)}`;
  }
}
