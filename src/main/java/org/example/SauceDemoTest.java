package org.example;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;

import org.openqa.selenium.By;
import org.openqa.selenium.NoSuchElementException;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;

import io.github.bonigarcia.wdm.WebDriverManager;

/**
 * SauceDemoTest — Proyecto: Java + Selenium (sin JUnit)
 *
 * Prueba todos los usuarios permitidos en https://www.saucedemo.com:
 *   - standard_user
 *   - locked_out_user
 *   - problem_user
 *   - performance_glitch_user
 *   - error_user
 *   - visual_user
 *
 * Cada sesión:
 *   1. Inicia sesión
 *   2. Intenta agregar 4 artículos al carrito
 *   3. Valida el contador del carrito
 *   4. Escribe el resultado en log/results.log
 */
public class SauceDemoTest {

    // ── Constantes ────────────────────────────────────────────────────────────
    private static final String BASE_URL  = "https://www.saucedemo.com";
    private static final String PASSWORD  = "secret_sauce";
    private static final int    TIMEOUT_S = 15;

    /** Usuarios a probar (en el mismo orden que el enunciado). */
    private static final String[] USERS = {
        "standard_user",
        "locked_out_user",
        "problem_user",
        "performance_glitch_user",
        "error_user",
        "visual_user"
    };

    /**
     * Productos a agregar (data-test del botón "Add to cart" en la página).
     * Se intentan agregar los primeros 4 artículos del inventario.
     */
    private static final String[] PRODUCT_DATA_TESTS = {
        "add-to-cart-sauce-labs-backpack",
        "add-to-cart-sauce-labs-bike-light",
        "add-to-cart-sauce-labs-bolt-t-shirt",
        "add-to-cart-sauce-labs-fleece-jacket"
    };

    // ── Directorios de salida ─────────────────────────────────────────────────
    private static final String LOG_DIR  = "log";
    private static final String LOG_FILE = LOG_DIR + "/results.log";

    // ── Writer global para el archivo de log ─────────────────────────────────
    private static PrintWriter logWriter;

    // ─────────────────────────────────────────────────────────────────────────
    public static void main(String[] args) throws Exception {

        prepareDirectories();
        setupLogWriter();

        // Resumen final: usuario → resultado
        Map<String, String> summary = new LinkedHashMap<>();

        logLine("╔══════════════════════════════════════════════════════════════╗");
        logLine("║          SauceDemo — Prueba Java + Selenium (sin JUnit)      ║");
        logLine("║  Fecha: " + LocalDateTime.now().format(
                    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")) +
                "                                    ║");
        logLine("╚══════════════════════════════════════════════════════════════╝");

        for (String user : USERS) {
            String result = runTestForUser(user);
            summary.put(user, result);
        }

        // ── Tabla resumen ────────────────────────────────────────────────────
        logLine("");
        logLine("┌──────────────────────────────────────────────────────────────┐");
        logLine("│                        RESUMEN FINAL                         │");
        logLine("├──────────────────────────┬───────────────────────────────────┤");
        logLine("│ Usuario                  │ Resultado                         │");
        logLine("├──────────────────────────┼───────────────────────────────────┤");
        for (Map.Entry<String, String> entry : summary.entrySet()) {
            String row = String.format("│ %-24s │ %-33s │",
                    entry.getKey(), entry.getValue());
            logLine(row);
        }
        logLine("└──────────────────────────┴───────────────────────────────────┘");
        logLine("Log guardado en: " + new File(LOG_FILE).getAbsolutePath());

        if (logWriter != null) logWriter.close();
    }

    // ─────────────────────────────────────────────────────────────────────────
    /**
     * Ejecuta la prueba completa para un usuario dado.
     * @return texto con el resultado ("PASS", "FAIL – <motivo>", "BLOQUEADO", etc.)
     */
    private static String runTestForUser(String user) {
        logLine("");
        logLine("════════════════════════════════════════════════════════════════");
        logLine("  Usuario: " + user);
        logLine("════════════════════════════════════════════════════════════════");

        WebDriver driver = null;
        try {
            // ── Iniciar WebDriver ────────────────────────────────────────────
            WebDriverManager.chromedriver().setup();
            ChromeOptions options = new ChromeOptions();
            options.addArguments("--start-maximized");
            // Sin "--headless" para que se vea la ventana; quitar el # para headless:
            // options.addArguments("--headless=new");
            driver = new ChromeDriver(options);

            WebDriverWait wait = new WebDriverWait(driver, Duration.ofSeconds(TIMEOUT_S));

            // ── Navegar a la página ──────────────────────────────────────────
            driver.get(BASE_URL);
            logLine("[INFO]  Página cargada: " + BASE_URL);

            // ── Login ────────────────────────────────────────────────────────
            driver.findElement(By.id("user-name")).sendKeys(user);
            driver.findElement(By.id("password")).sendKeys(PASSWORD);
            driver.findElement(By.id("login-button")).click();
            logLine("[INFO]  Credenciales enviadas para: " + user);

            // ── Detectar error de login (e.g. locked_out_user) ───────────────
            try {
                WebElement errorEl = driver.findElement(
                        By.cssSelector("[data-test='error']"));
                if (errorEl.isDisplayed()) {
                    String errorMsg = errorEl.getText();
                    logLine("[WARN]  Error de login detectado: " + errorMsg);
                    return "BLOQUEADO – " + errorMsg;
                }
            } catch (NoSuchElementException ignored) {
                // No hay error: el login fue exitoso
            }

            // ── Esperar inventario ───────────────────────────────────────────
            wait.until(ExpectedConditions.presenceOfElementLocated(
                    By.id("inventory_container")));
            logLine("[OK]    Inventario cargado");

            // ── Agregar 4 artículos ──────────────────────────────────────────
            int added = 0;
            for (String dataTest : PRODUCT_DATA_TESTS) {
                try {
                    WebElement btn = wait.until(ExpectedConditions.elementToBeClickable(
                            By.cssSelector("[data-test='" + dataTest + "']")));
                    String productLabel = dataTest
                            .replace("add-to-cart-sauce-labs-", "")
                            .replace("add-to-cart-", "")
                            .replace("-", " ");
                    btn.click();
                    added++;
                    logLine("[OK]    Artículo agregado (" + added + "/4): " + productLabel);
                } catch (Exception ex) {
                    logLine("[WARN]  No se pudo agregar el artículo '"
                            + dataTest + "': " + ex.getMessage());
                }
            }

            // ── Verificar contador del carrito ───────────────────────────────
            String badgeText = "(sin badge)";
            try {
                WebElement badge = wait.until(ExpectedConditions.presenceOfElementLocated(
                        By.className("shopping_cart_badge")));
                badgeText = badge.getText().trim();
            } catch (Exception ex) {
                logLine("[WARN]  No se pudo leer el badge del carrito: " + ex.getMessage());
            }

            boolean pass = "4".equals(badgeText) && added == 4;
            String status = pass ? "PASS" : "FAIL";

            logLine("[INFO]  Artículos añadidos en sesión : " + added);
            logLine("[INFO]  Badge del carrito             : " + badgeText);

            if (pass) {
                logLine("[PASS]  ✔ Se agregaron correctamente 4 artículos al carrito.");
            } else {
                logLine("[FAIL]  ✘ Resultado inesperado (añadidos=" + added
                        + ", badge=" + badgeText + ")");
            }

            return pass
                    ? "PASS – carrito=" + badgeText
                    : "FAIL – añadidos=" + added + " badge=" + badgeText;

        } catch (Exception ex) {
            logLine("[ERROR] Excepción inesperada: " + ex.getClass().getSimpleName()
                    + " – " + ex.getMessage());
            return "ERROR – " + ex.getClass().getSimpleName();

        } finally {
            if (driver != null) {
                driver.quit();
                logLine("[INFO]  Navegador cerrado.");
            }
        }
    }

    // ── Utilidades ────────────────────────────────────────────────────────────

    /** Imprime en consola Y escribe en el archivo de log. */
    private static void logLine(String msg) {
        String ts = LocalDateTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"));
        String line = "[" + ts + "] " + msg;
        System.out.println(line);
        if (logWriter != null) {
            logWriter.println(line);
            logWriter.flush();
        }
    }

    /** Crea las carpetas de salida si no existen. */
    private static void prepareDirectories() throws IOException {
        Files.createDirectories(Paths.get(LOG_DIR));
    }

    /** Configura el writer del archivo de log. */
    private static void setupLogWriter() throws IOException {
        logWriter = new PrintWriter(new FileWriter(LOG_FILE, true));
        logWriter.println();
        logWriter.println("=== Nueva ejecución: "
                + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
                + " ===");
        logWriter.flush();
    }
}
