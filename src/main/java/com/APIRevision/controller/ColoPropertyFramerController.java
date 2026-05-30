package com.APIRevision.controller;

import io.github.bonigarcia.wdm.WebDriverManager;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.openqa.selenium.*;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;

@RestController
@RequestMapping("/api/framer")
@CrossOrigin(origins = "*")
public class ColoPropertyFramerController {

    private static final String COLO_BASE_URL =
            "https://www.coloproperty.com/framer/";

    private static final String COLO_ORIGIN =
            "https://www.coloproperty.com";

    private WebDriver driver;



    @PreDestroy
    public void teardown() {
        if (driver != null) {
            driver.quit();
        }
    }

    @GetMapping("/{id}")
    public synchronized ResponseEntity<String> getFrameHtml(
            @PathVariable int id) {

        try {

            driver.get(COLO_BASE_URL + id);

            waitForLoad(driver);

            String html = driver.getPageSource();

            // Remove Cloudflare challenge scripts
            html = html.replaceAll(
                    "(?is)<script[^>]*cdn-cgi[^>]*>.*?</script>",
                    "");

            // Remove Turnstile scripts
            html = html.replaceAll(
                    "(?is)<script[^>]*turnstile[^>]*>.*?</script>",
                    "");

            // Remove CSP meta tags
            html = html.replaceAll(
                    "(?is)<meta[^>]*Content-Security-Policy[^>]*>",
                    "");

            html = injectBaseTag(html, COLO_ORIGIN);

            System.out.println(
                    "Current URL: " + driver.getCurrentUrl());

            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_TYPE,
                            "text/html; charset=UTF-8")
                    .header("X-Frame-Options", "ALLOWALL")
                    .header("Content-Security-Policy",
                            "frame-ancestors *")
                    .body(html);

        } catch (Exception ex) {

            ex.printStackTrace();

            return ResponseEntity.internalServerError()
                    .body("Error : " + ex.getMessage());
        }
    }

    @GetMapping("/{id}/iframe")
    public ResponseEntity<String> getFrameIframe(
            @PathVariable int id) {

        String internalUrl =
                "https://apirevision.onrender.com/api/framer/" + id;

        String html = """
                <!DOCTYPE html>
                <html>
                <head>
                    <meta charset="UTF-8">
                    <title>Frame</title>
                    <style>
                        html,body{
                            margin:0;
                            padding:0;
                            height:100%;
                        }
                        iframe{
                            width:100%;
                            height:100vh;
                            border:none;
                        }
                    </style>
                </head>
                <body>
                    <iframe src="%s"></iframe>
                </body>
                </html>
                """.formatted(internalUrl);

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE,
                        "text/html; charset=UTF-8")
                .body(html);
    }

    private void waitForLoad(WebDriver driver)
            throws InterruptedException {

        new WebDriverWait(driver, Duration.ofSeconds(30))
                .until(d ->
                        ((JavascriptExecutor) d)
                                .executeScript(
                                        "return document.readyState")
                                .equals("complete"));

        for (int i = 0; i < 15; i++) {

            String source = driver.getPageSource();

            if (!source.contains(
                    "Performing security verification")
                    && !source.contains(
                    "Verifying you are human")
                    && !source.contains(
                    "challenge-platform")) {
                break;
            }

            Thread.sleep(1000);
        }
    }

    private String injectBaseTag(
            String html,
            String baseUrl) {

        String baseTag =
                "<base href=\"" + baseUrl + "/\">";

        if (html.contains("<head>")) {
            return html.replace(
                    "<head>",
                    "<head>" + baseTag);
        }

        return baseTag + html;
    }

    private WebDriver buildDriver() {

        ChromeOptions options = new ChromeOptions();

        // Disable temporarily for testing
        // options.addArguments("--headless=new");

        options.addArguments("--no-sandbox");
        options.addArguments("--disable-dev-shm-usage");
        options.addArguments("--disable-gpu");
        options.addArguments("--window-size=1920,1080");
        options.addArguments(
                "--disable-blink-features=AutomationControlled");

        return new ChromeDriver(options);
    }
    @PostConstruct
    public void setupDriver() {
        System.out.println("Controller initialized");
    }
    private WebDriver getDriver() {

        if (driver == null) {
            WebDriverManager.chromedriver().setup();
            driver = buildDriver();
        }

        return driver;
    }

}