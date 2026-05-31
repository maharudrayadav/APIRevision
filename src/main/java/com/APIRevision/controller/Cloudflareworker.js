/**
 * Cloudflare Worker — Proxy for ColoProperty
 *
 * Deploy at: https://workers.cloudflare.com (free tier)
 * Your worker URL: https://colo-proxy.YOUR-NAME.workers.dev
 *
 * Set in application.properties:
 *   cloudflare.worker.enabled=true
 *   cloudflare.worker.url=https://colo-proxy.YOUR-NAME.workers.dev
 */
export default {
  async fetch(request) {
    const url    = new URL(request.url);
    const target = "https://www.coloproperty.com" + url.pathname + url.search;

    const response = await fetch(target, {
      method: request.method,
      headers: {
        "User-Agent":      "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36",
        "Accept":          "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
        "Accept-Language": "en-US,en;q=0.9",
        "Referer":         "https://www.google.com/",
        "Cache-Control":   "no-cache"
      },
      redirect: "follow"
    });

    // Clone response and strip Cloudflare blocking headers
    const newHeaders = new Headers(response.headers);
    newHeaders.delete("X-Frame-Options");
    newHeaders.set("Access-Control-Allow-Origin", "*");
    newHeaders.set("Content-Security-Policy",     "frame-ancestors *");

    return new Response(response.body, {
      status:  response.status,
      headers: newHeaders
    });
  }
};