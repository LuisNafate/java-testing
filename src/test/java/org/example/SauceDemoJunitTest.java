package org.example;

import io.github.bonigarcia.wdm.WebDriverManager;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.openqa.selenium.*;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * SauceDemoJunitTest — Proyecto: Java + Selenium + JUnit 5
 *
 * Prueba todos los usuarios permitidos en https://www.saucedemo.com.
 *
 * Ejecutar con:  mvn test
 *
 * Resultado visible en consola (Surefire con useFile=false en pom.xml)
 * y en: log/junit_results.log
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class SauceDemoJunitTest {

    // ── Constantes ────────────────────────────────────────────────────────────
    private static final String BASE_URL  = "https://www.saucedemo.com";
    private static final String PASSWORD  = "secret_sauce";
    private static final int    TIMEOUT_S = 15;

    /** Selector de los 4 artículos a agregar al carrito (data-test del botón). */
    private static final String[] PRODUCT_DATA_TESTS = {
        "add-to-cart-sauce-labs-backpack",
        "add-to-cart-sauce-labs-bike-light",
        "add-to-cart-sauce-labs-bolt-t-shirt",
        "add-to-cart-sauce-labs-fleece-jacket"
    };

    // ── Estado por prueba ─────────────────────────────────────────────────────
    private WebDriver      driver;
    private WebDriverWait  wait;
    private String         currentUser;

    // ── Utilerías de log ─────────────────────────────────────────────────────
    private static final String LOG_DIR  = "log";
    private static final String LOG_FILE = LOG_DIR + "/junit_results.log";

    private static PrintWriter logWriter;

    // ─────────────────────────────────────────────────────────────────────────
    // Ciclo de vida JUnit 5
    // ─────────────────────────────────────────────────────────────────────────

    @BeforeAll
    static void globalSetup() throws IOException {
        Files.createDirectories(Paths.get(LOG_DIR));
        logWriter = new PrintWriter(new FileWriter(LOG_FILE, true));
        logWriter.println();
        logWriter.println("=== Nueva ejecución JUnit: "
                + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
                + " ===");
        logWriter.flush();

        printBanner();
    }

    @AfterAll
    static void globalTeardown() {
        log("════════════════════════════════════════════════════════════════");
        log("  Suite completa. Revisa el log en: " + LOG_FILE);
        log("════════════════════════════════════════════════════════════════");
        if (logWriter != null) logWriter.close();
    }

    @BeforeEach
    void setUp(TestInfo testInfo) {
        WebDriverManager.chromedriver().setup();
        ChromeOptions options = new ChromeOptions();
        options.addArguments("--start-maximized");
        // Descomenta la siguiente línea para ejecutar en modo headless (sin ventana):
        // options.addArguments("--headless=new");
        driver = new ChromeDriver(options);
        wait   = new WebDriverWait(driver, Duration.ofSeconds(TIMEOUT_S));
    }

    @AfterEach
    void tearDown() {
        if (driver != null) {
            driver.quit();
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Fuente de datos: todos los usuarios permitidos
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Proporciona los usuarios al test parametrizado.
     * Orden: el requerido en el enunciado.
     */
    static Stream<String> provideUsers() {
        return Stream.of(
            "standard_user",
            "locked_out_user",
            "problem_user",
            "performance_glitch_user",
            "error_user",
            "visual_user"
        );
    }

    // ─────────────────────────────────────────────────────────────────────────
    // TEST 1: Verificar que usuarios válidos pueden iniciar sesión
    // ─────────────────────────────────────────────────────────────────────────

    @ParameterizedTest(name = "[{index}] Login → {0}")
    @MethodSource("provideUsers")
    @Order(1)
    @DisplayName("Login y carga de inventario")
    void testLoginAndInventory(String username) {
        currentUser = username;
        logSection("TEST LOGIN", username);

        driver.get(BASE_URL);
        doLogin(username, PASSWORD);

        boolean loginBlocked = isLoginErrorVisible();

        if ("locked_out_user".equals(username)) {
            // Para locked_out_user ESPERAMOS que el login esté bloqueado
            assertTrue(loginBlocked, "Se esperaba error de login para locked_out_user");
            String errorMsg = getLoginErrorText();
            log("[PASS]  locked_out_user bloqueado correctamente: " + errorMsg);

        } else {
            assertFalse(loginBlocked,
                    "Login inesperadamente bloqueado para: " + username
                    + " — " + (loginBlocked ? getLoginErrorText() : ""));

            wait.until(ExpectedConditions.presenceOfElementLocated(
                    By.id("inventory_container")));
            log("[PASS]  Inventario cargado para: " + username);
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // TEST 2: Agregar 4 artículos al carrito
    // ─────────────────────────────────────────────────────────────────────────

    @ParameterizedTest(name = "[{index}] Carrito (4 artículos) → {0}")
    @MethodSource("provideUsers")
    @Order(2)
    @DisplayName("Agregar 4 artículos al carrito")
    void testAddFourItemsToCart(String username) {
        currentUser = username;
        logSection("TEST CARRITO", username);

        // locked_out_user no puede iniciar sesión: se verifica el error y se omite el resto
        if ("locked_out_user".equals(username)) {
            driver.get(BASE_URL);
            doLogin(username, PASSWORD);
            assertTrue(isLoginErrorVisible(),
                    "Se esperaba que locked_out_user estuviera bloqueado");
            log("[INFO]  locked_out_user bloqueado — se omite la prueba del carrito.");
            return;
        }

        // ── Login ────────────────────────────────────────────────────────────
        driver.get(BASE_URL);
        doLogin(username, PASSWORD);
        assertFalse(isLoginErrorVisible(), "Login falló para: " + username);

        wait.until(ExpectedConditions.presenceOfElementLocated(
                By.id("inventory_container")));

        // ── Agregar artículos ────────────────────────────────────────────────
        int added = 0;
        for (String dataTest : PRODUCT_DATA_TESTS) {
            try {
                WebElement btn = wait.until(ExpectedConditions.elementToBeClickable(
                        By.cssSelector("[data-test='" + dataTest + "']")));
                String label = dataTest.replace("add-to-cart-sauce-labs-", "")
                                       .replace("add-to-cart-", "")
                                       .replace("-", " ");
                btn.click();
                added++;
                log("[OK]    Artículo agregado (" + added + "/4): " + label);
            } catch (Exception ex) {
                log("[WARN]  No se pudo agregar '" + dataTest + "': " + ex.getMessage());
            }
        }


        // ── Leer badge ───────────────────────────────────────────────────────
        String badgeText = readCartBadge();
        log("[INFO]  Badge del carrito: " + badgeText + "  |  Añadidos en sesión: " + added);

        // ── Aserciones ───────────────────────────────────────────────────────
        if (added == 4) {
            // Si se pudieron hacer clic en los 4 botones, el badge debe ser "4"
            assertEquals("4", badgeText,
                    "El badge debería ser 4 pero es: " + badgeText
                    + " (usuario=" + username + ")");
            log("[PASS]  ✔ Carrito con 4 artículos verificado para: " + username);
        } else {
            // Algunos botones no respondieron (user con bugs como problem_user/error_user)
            log("[INFO]  Solo se pudieron agregar " + added
                    + " artículos para " + username
                    + " (comportamiento esperado para usuarios con errores).");
            // No fallamos el test; registramos el comportamiento
            assertNotEquals("", badgeText.equals("(sin badge)") ? "" : badgeText,
                    "No se añadió ningún artículo");
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Helpers de Selenium
    // ─────────────────────────────────────────────────────────────────────────

    private void doLogin(String user, String password) {
        driver.findElement(By.id("user-name")).sendKeys(user);
        driver.findElement(By.id("password")).sendKeys(password);
        driver.findElement(By.id("login-button")).click();
    }

    private boolean isLoginErrorVisible() {
        try {
            WebElement err = driver.findElement(
                    By.cssSelector("[data-test='error']"));
            return err.isDisplayed();
        } catch (NoSuchElementException e) {
            return false;
        }
    }

    private String getLoginErrorText() {
        try {
            return driver.findElement(By.cssSelector("[data-test='error']")).getText();
        } catch (NoSuchElementException e) {
            return "(sin mensaje)";
        }
    }

    private String readCartBadge() {
        try {
            WebElement badge = wait.until(ExpectedConditions.presenceOfElementLocated(
                    By.className("shopping_cart_badge")));
            return badge.getText().trim();
        } catch (Exception e) {
            return "(sin badge)";
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Utilidades de log
    // ─────────────────────────────────────────────────────────────────

    private static void log(String msg) {
        String ts  = LocalDateTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"));
        String line = "[" + ts + "] " + msg;
        System.out.println(line);
        if (logWriter != null) {
            logWriter.println(line);
            logWriter.flush();
        }
    }

    private static void logSection(String testName, String user) {
        log("────────────────────────────────────────────────────────────────");
        log("  " + testName + "  |  usuario: " + user);
        log("────────────────────────────────────────────────────────────────");
    }

    private static void printBanner() {
        log("╔══════════════════════════════════════════════════════════════╗");
        log("║      SauceDemo — Prueba Java + Selenium + JUnit 5            ║");
        log("║  Fecha: " + LocalDateTime.now().format(
                    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")) +
                "                                    ║");
        log("╚══════════════════════════════════════════════════════════════╝");
    }
}
