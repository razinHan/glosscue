// What the website tells every browser about itself. The host sends it, and the tests use the same.
const POLICY = ["default-src 'none'", "script-src 'self'", "style-src 'self'", "img-src 'self' https://i.ytimg.com", "font-src 'self'",
  "connect-src 'self' https://generativelanguage.googleapis.com", "frame-src https://www.youtube-nocookie.com",
  "frame-ancestors 'none'", "form-action 'none'", "base-uri 'none'"].join("; ");
export const HEADERS = {
  "Content-Security-Policy": POLICY,
  "X-Frame-Options": "DENY",
  "X-Content-Type-Options": "nosniff",
  "Referrer-Policy": "no-referrer",
  "Permissions-Policy": "camera=(), microphone=(), geolocation=(), payment=()",
  "Cross-Origin-Opener-Policy": "same-origin",
  "Strict-Transport-Security": "max-age=31536000",
};
