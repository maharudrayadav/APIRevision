package com.APIRevision.controller;

import io.github.bonigarcia.wdm.WebDriverManager;
import org.openqa.selenium.*;
import org.openqa.selenium.chrome.*;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

import jakarta.annotation.PostConstruct;
import java.io.File;
import java.nio.file.Files;
import java.time.Duration;
import java.util.Base64;

@RestController
@RequestMapping("/api/framer")
@CrossOrigin(origins = "*")
public class ColoPropertyFramerController {

    private static final String COLO_BASE_URL  = "https://www.coloproperty.com/framer/";
    private static final String COLO_ORIGIN    = "https://www.coloproperty.com";

    @PostConstruct
    public void setupDriver() {
        WebDriverManager.chromedriver().setup();
    }

    // ── 1. Full rendered HTML with all assets fixed ───────────────────────────
    @GetMapping("/{id}")
    public ResponseEntity<String> getFrameHtml(@PathVariable int id) {
        WebDriver driver = buildDriver();
        try {
            driver.get(COLO_BASE_URL + id);
            waitForLoad(driver);

            String pageSource = driver.getPageSource();

            // Inject <base> tag so all relative URLs (CSS, JS, images) resolve correctly
            String fixed = injectBaseTag(pageSource, COLO_ORIGIN);

            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_TYPE, "text/html; charset=UTF-8")
                    .header("X-Frame-Options", "ALLOWALL")
                    .header("Content-Security-Policy", "frame-ancestors *")
                    .body(fixed);

        } catch (Exception ex) {
            return errorResponse(id, ex.getMessage());
        } finally {
            driver.quit();
        }
    }

    // ── 2. Full-screen iframe pointing to our own /api/framer/{id} ────────────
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

    // ── 3. Screenshot as base64 PNG ───────────────────────────────────────────
    @GetMapping("/{id}/screenshot")
    public ResponseEntity<String> getFrameScreenshot(@PathVariable int id) {
        WebDriver driver = buildDriver();
        try {
            driver.get(COLO_BASE_URL + id);
            waitForLoad(driver);

            File   screenshotFile = ((TakesScreenshot) driver).getScreenshotAs(OutputType.FILE);
            byte[] imageBytes     = Files.readAllBytes(screenshotFile.toPath());
            String base64Image    = Base64.getEncoder().encodeToString(imageBytes);

            String html = """
                <!DOCTYPE html>
                <html lang="en">
                <head>
                    <meta charset="UTF-8"/>
                    <meta name="viewport" content="width=device-width, initial-scale=1.0"/>
                    <title>ColoProperty Screenshot – Frame %d</title>
                    <style>
                        * { margin: 0; padding: 0; box-sizing: border-box; }
                        body { background: #fff; }
                        img { width: 100%%; display: block; }
                    </style>
                </head>
                <body>
                    <img src="data:image/png;base64,%s" alt="ColoProperty Frame %d"/>
                </body>
                </html>
                """.formatted(id, base64Image, id);

            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_TYPE, "text/html; charset=UTF-8")
                    .body(html);

        } catch (Exception ex) {
            return errorResponse(id, ex.getMessage());
        } finally {
            driver.quit();
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Inject <base href> right after <head> so all relative assets resolve
    // ─────────────────────────────────────────────────────────────────────────
    private String injectBaseTag(String html, String baseUrl) {
        String baseTag = "<base href=\"" + baseUrl + "/\" target=\"_self\">";

        // Try injecting after <head>
        if (html.contains("<head>")) {
            return html.replace("<head>", "<head>" + baseTag);
        }
        // Try after <head ...> with attributes
        if (html.toLowerCase().contains("<head")) {
            return html.replaceFirst("(?i)<head[^>]*>", "$0" + baseTag);
        }
        // Fallback: prepend base tag
        return baseTag + html;
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Shared: wait for full page load + JS render
    // ─────────────────────────────────────────────────────────────────────────
    private void waitForLoad(WebDriver driver) throws InterruptedException {
        new WebDriverWait(driver, Duration.ofSeconds(15))
                .until(d -> ((JavascriptExecutor) d)
                        .executeScript("return document.readyState")
                        .equals("complete"));
        Thread.sleep(3000); // Wait for dynamic JS content to render
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Shared: build headless Chrome — mimics real browser
    // ─────────────────────────────────────────────────────────────────────────
    private WebDriver buildDriver() {
        ChromeOptions options = new ChromeOptions();
        options.addArguments("--headless=new");
        options.addArguments("--no-sandbox");
        options.addArguments("--disable-dev-shm-usage");
        options.addArguments("--disable-gpu");
        options.addArguments("--window-size=1920,1080");
        options.addArguments("--disable-blink-features=AutomationControlled");
        options.addArguments("--remote-allow-origins=*");
        options.addArguments("--enable-cookies");
        options.addArguments("--user-agent=Mozilla/5.0 (Windows NT 10.0; Win64; x64) " +
                "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36");
        options.setExperimentalOption("excludeSwitches", new String[]{"enable-automation"});
        return new ChromeDriver(options);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Shared: error HTML page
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
                    h2 { color: #cc0000; }
                    p  { color: #333; margin-top: 10px; font-size: 14px; }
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