package com.APIRevision.controller;

import com.microsoft.playwright.*;

import com.microsoft.playwright.options.WaitUntilState;
import com.microsoft.playwright.options.Proxy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.util.Base64;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/framer")
@CrossOrigin(origins = "*")
public class ColoPropertyFramerController {

    private static final String COLO_BASE_URL = "https://www.coloproperty.com/framer/";
    private static final String COLO_ORIGIN   = "https://www.coloproperty.com";

    // ── Proxy config — set in application.properties ──────────────────────────
    // Option A: Residential proxy (Bright Data / Oxylabs / SmartProxy)
    @Value("${proxy.enabled:false}")
    private boolean proxyEnabled;

    @Value("${proxy.host:}")
    private String proxyHost;

    @Value("${proxy.username:}")
    private String proxyUsername;

    @Value("${proxy.password:}")
    private String proxyPassword;

    // Option B: Cloudflare Worker URL (your worker domain)
    @Value("${cloudflare.worker.url:}")
    private String cloudflareWorkerUrl;

    @Value("${cloudflare.worker.enabled:false}")
    private boolean cloudflareWorkerEnabled;

    private Playwright playwright;
    private Browser     browser;

    @PostConstruct
    public void setup() {
        playwright = Playwright.create();

        BrowserType.LaunchOptions launchOptions = new BrowserType.LaunchOptions()
                .setHeadless(true)
                .setArgs(List.of(
                        "--no-sandbox",
                        "--disable-dev-shm-usage",
                        "--disable-blink-features=AutomationControlled",
                        "--disable-extensions",
                        "--single-process"
                ));

        // Use residential proxy if enabled
        if (proxyEnabled && proxyHost != null && !proxyHost.isEmpty()) {
            launchOptions.setProxy(new Proxy(proxyHost)
                    .setUsername(proxyUsername)
                    .setPassword(proxyPassword));
            System.out.println("✅ Using residential proxy: " + proxyHost);
        } else if (cloudflareWorkerEnabled && cloudflareWorkerUrl != null && !cloudflareWorkerUrl.isEmpty()) {
            System.out.println("✅ Using Cloudflare Worker: " + cloudflareWorkerUrl);
        } else {
            System.out.println("⚠️ No proxy configured — direct requests may be blocked by Cloudflare");
        }

        browser = playwright.chromium().launch(launchOptions);
    }

    @PreDestroy
    public void teardown() {
        if (browser    != null) browser.close();
        if (playwright != null) playwright.close();
    }

    // ── 1. Full interactive HTML ──────────────────────────────────────────────
    @GetMapping("/{id}")
    public synchronized ResponseEntity<String> getFrameHtml(@PathVariable int id) {
        try (BrowserContext context = browser.newContext(new Browser.NewContextOptions()
                .setUserAgent("Mozilla/5.0 (Windows NT 10.0; Win64; x64) " +
                        "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36")
                .setViewportSize(1920, 1080)
                .setLocale("en-US")
                .setExtraHTTPHeaders(Map.of(
                        "Accept-Language", "en-US,en;q=0.9",
                        "Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
                        "Referer", "https://www.google.com/"
                )))) {

            // Hide all automation signals
            context.addInitScript("""
                Object.defineProperty(navigator, 'webdriver',  { get: () => undefined });
                Object.defineProperty(navigator, 'plugins',    { get: () => [1, 2, 3, 4, 5] });
                Object.defineProperty(navigator, 'languages',  { get: () => ['en-US', 'en'] });
                Object.defineProperty(navigator, 'platform',   { get: () => 'Win32' });
                window.chrome = { runtime: {}, loadTimes: () => {}, csi: () => {}, app: {} };
                Object.defineProperty(navigator, 'permissions', {
                    get: () => ({ query: () => Promise.resolve({ state: 'granted' }) })
                });
            """);

            Page   page    = context.newPage();
            String target  = resolveUrl(id);

            page.navigate(target, new Page.NavigateOptions()
                    .setWaitUntil(WaitUntilState.NETWORKIDLE)
                    .setTimeout(30000));

            page.waitForTimeout(1500);

            String pageSource = page.content();
            String fixed      = rewriteAssetUrls(pageSource);

            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_TYPE, "text/html; charset=UTF-8")
                    .header("X-Frame-Options", "ALLOWALL")
                    .header("Content-Security-Policy", "frame-ancestors *")
                    .body(fixed);

        } catch (Exception ex) {
            return errorResponse(id, ex.getMessage());
        }
    }

    // ── 2. Full-screen iframe ─────────────────────────────────────────────────
    @GetMapping("/{id}/iframe")
    public ResponseEntity<String> getFrameIframe(@PathVariable int id) {
        String internalUrl = "/api/framer/" + id;
        String html = """
            <!DOCTYPE html>
            <html lang="en">
            <head>
                <meta charset="UTF-8"/>
                <meta name="viewport" content="width=device-width, initial-scale=1.0"/>
                <title>ColoProperty – Frame %d</title>
                <style>
                    * { margin: 0; padding: 0; box-sizing: border-box; }
                    html, body { width: 100%%; height: 100%%; overflow: hidden; background: #fff; }
                    iframe { width: 100%%; height: 100vh; border: none; display: block; }
                </style>
            </head>
            <body>
                <iframe
                    src="%s"
                    title="ColoProperty MLS Listings – Frame %d"
                    allowfullscreen
                    allow="geolocation *"
                    loading="eager"
                    sandbox="allow-scripts allow-same-origin allow-forms allow-popups allow-top-navigation">
                </iframe>
            </body>
            </html>
            """.formatted(id, internalUrl, id);

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, "text/html; charset=UTF-8")
                .header("X-Frame-Options", "ALLOWALL")
                .header("Content-Security-Policy", "frame-ancestors *")
                .body(html);
    }

    // ── 3. Screenshot ─────────────────────────────────────────────────────────
    @GetMapping("/{id}/screenshot")
    public synchronized ResponseEntity<String> getFrameScreenshot(@PathVariable int id) {
        try (BrowserContext context = browser.newContext(new Browser.NewContextOptions()
                .setUserAgent("Mozilla/5.0 (Windows NT 10.0; Win64; x64) " +
                        "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36")
                .setViewportSize(1920, 1080))) {

            context.addInitScript(
                    "Object.defineProperty(navigator, 'webdriver', { get: () => undefined });"
            );

            Page page = context.newPage();
            page.navigate(resolveUrl(id), new Page.NavigateOptions()
                    .setWaitUntil(WaitUntilState.NETWORKIDLE)
                    .setTimeout(30000));
            page.waitForTimeout(1500);

            byte[] imageBytes  = page.screenshot(new Page.ScreenshotOptions().setFullPage(true));
            String base64Image = Base64.getEncoder().encodeToString(imageBytes);

            String html = """
                <!DOCTYPE html>
                <html lang="en">
                <head>
                    <meta charset="UTF-8"/>
                    <title>ColoProperty Screenshot – Frame %d</title>
                    <style>
                        * { margin: 0; padding: 0; box-sizing: border-box; }
                        body { background: #fff; }
                        img { width: 100%%; display: block; }
                    </style>
                </head>
                <body>
                    <img src="data:image/png;base64,%s" alt="Frame %d"/>
                </body>
                </html>
                """.formatted(id, base64Image, id);

            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_TYPE, "text/html; charset=UTF-8")
                    .body(html);

        } catch (Exception ex) {
            return errorResponse(id, ex.getMessage());
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Resolve URL — use Cloudflare Worker if enabled, else direct
    // ─────────────────────────────────────────────────────────────────────────
    private String resolveUrl(int id) {
        if (cloudflareWorkerEnabled && cloudflareWorkerUrl != null && !cloudflareWorkerUrl.isEmpty()) {
            // Worker proxies the request from a trusted Cloudflare IP
            return cloudflareWorkerUrl + "/framer/" + id;
        }
        return COLO_BASE_URL + id;
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Rewrite asset URLs to proxy through our server
    // ─────────────────────────────────────────────────────────────────────────
    private String rewriteAssetUrls(String html) {
        html = html.replace(
                "https://www.coloproperty.com",
                "/api/framer/proxy?url=https://www.coloproperty.com"
        );
        html = html.replaceAll(
                "(href|src|action)=\"/(?!api/framer/)([^\"]+)\"",
                "$1=\"/api/framer/proxy?url=" + COLO_ORIGIN + "/$2\""
        );
        return html;
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Error page
    // ─────────────────────────────────────────────────────────────────────────
    private ResponseEntity<String> errorResponse(int frameId, String message) {
        String html = """
            <!DOCTYPE html>
            <html lang="en">
            <head>
                <meta charset="UTF-8"/>
                <title>Error – Frame %d</title>
                <style>
                    body { font-family: sans-serif; padding: 40px; background: #fff2f2; }
                    h2   { color: #cc0000; }
                    p    { color: #333; margin-top: 10px; font-size: 14px; }
                </style>
            </head>
            <body>
                <h2>Could not load frame %d</h2>
                <p>%s</p>
            </body>
            </html>
            """.formatted(frameId, frameId, message);

        return ResponseEntity
                .status(HttpStatus.INTERNAL_SERVER_ERROR)
                .contentType(MediaType.TEXT_HTML)
                .body(html);
    }
}