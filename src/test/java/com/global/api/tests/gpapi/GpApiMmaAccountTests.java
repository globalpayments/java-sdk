package com.global.api.tests.gpapi;

import com.global.api.ServicesContainer;
import com.global.api.entities.BrowserData;
import com.global.api.entities.Customer;
import com.global.api.entities.Transaction;
import com.global.api.entities.enums.AuthenticationSource;
import com.global.api.entities.enums.Channel;
import com.global.api.entities.enums.ChallengeWindowSize;
import com.global.api.entities.enums.ColorDepth;
import com.global.api.entities.enums.FileProcessingActionType;
import com.global.api.entities.exceptions.ApiException;
import com.global.api.entities.exceptions.BuilderException;
import com.global.api.entities.exceptions.GatewayException;
import com.global.api.entities.gpApi.entities.AccessTokenInfo;
import com.global.api.logging.RequestConsoleLogger;
import com.global.api.paymentMethods.CreditCardData;
import com.global.api.paymentMethods.Installment;
import com.global.api.serviceConfigs.GpApiConfig;
import com.global.api.services.FraudService;
import com.global.api.services.InstallmentService;
import com.global.api.services.RecurringService;
import com.global.api.services.ReportingService;
import com.global.api.services.Secure3dService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

public class GpApiMmaAccountTests extends BaseGpApiTest {

    private static final String DEFAULT_CONFIG_NAME = "DefaultSale";
    private static final String MERCHANT_CONFIG_NAME = "MerchantSale";
    private static final String MMA_ACCOUNT_MERCHANT_CONFIG_NAME = "MmaAccountMerchantSale";

    private static final String MERCHANT_SCOPED_APP_ID = "";
    private static final String MERCHANT_SCOPED_APP_KEY = "";
    private static final String MERCHANT_SCOPED_MERCHANT_ID = "";
    private static final String MERCHANT_SCOPED_ACCOUNT_NAME = "";

    private static final String PARTNER_APP_ID = "";
    private static final String PARTNER_APP_KEY = "";
    private static final String MMA_ACCOUNT_ID = "";
    private static final String MMA_ACCOUNT_MERCHANT_ID = "";

    private CreditCardData visaCard;
    private CreditCardData masterCard;
    private GpApiConfig mmaAccountMerchantConfig;

    @BeforeEach
    public void setUp() throws ApiException {
        ServicesContainer.getInstance();
        ServicesContainer.removeConfig();
        ServicesContainer.removeConfig(DEFAULT_CONFIG_NAME);
        ServicesContainer.removeConfig(MERCHANT_CONFIG_NAME);
        ServicesContainer.removeConfig(MMA_ACCOUNT_MERCHANT_CONFIG_NAME);

        GpApiConfig defaultConfig = gpApiSetup(APP_ID, APP_KEY, Channel.CardNotPresent);
        ServicesContainer.configureService(defaultConfig);

        GpApiConfig merchantScopedConfig = gpApiSetup(MERCHANT_SCOPED_APP_ID, MERCHANT_SCOPED_APP_KEY, Channel.CardPresent);
        merchantScopedConfig.setMerchantId(MERCHANT_SCOPED_MERCHANT_ID);
        merchantScopedConfig.setCountry("US");
        AccessTokenInfo accessTokenInfo = new AccessTokenInfo();
        accessTokenInfo.setTransactionProcessingAccountName(MERCHANT_SCOPED_ACCOUNT_NAME);
        merchantScopedConfig.setAccessTokenInfo(accessTokenInfo);
        ServicesContainer.configureService(merchantScopedConfig, MERCHANT_CONFIG_NAME);

        mmaAccountMerchantConfig = gpApiSetup(PARTNER_APP_ID, PARTNER_APP_KEY, Channel.CardNotPresent);
        mmaAccountMerchantConfig.setMerchantManagementAccountID(MMA_ACCOUNT_ID);
        mmaAccountMerchantConfig.setMerchantId(MMA_ACCOUNT_MERCHANT_ID);
        mmaAccountMerchantConfig.setEnableLogging(true);
        mmaAccountMerchantConfig.setRequestLogger(new RequestConsoleLogger());
        ServicesContainer.configureService(mmaAccountMerchantConfig, MMA_ACCOUNT_MERCHANT_CONFIG_NAME);

        visaCard = new CreditCardData();
        visaCard.setNumber("4263970000005262");
        visaCard.setExpMonth(expMonth);
        visaCard.setExpYear(expYear);
        visaCard.setCvn("123");
        visaCard.setCardHolderName("James Mason");

        masterCard = new CreditCardData();
        masterCard.setNumber("5425230000004415");
        masterCard.setExpMonth(12);
        masterCard.setExpYear(26);
        masterCard.setCvn("123");
        masterCard.setCardPresent(true);
    }

    @Test
    public void chargeCard_WithMultiMerchantTransactionsEndpoint_ReturnsSuccess() throws ApiException {
        Transaction response=masterCard
                .charge(new BigDecimal("1.01"))
                .withCurrency("USD")
                .execute(MMA_ACCOUNT_MERCHANT_CONFIG_NAME);
        assertNotNull(response);
        assertEquals("00",response.getResponseCode());
    }

    @Test
    public void chargeCard_WithMerchantTransactionsEndpoint_ReturnsSuccess() throws ApiException {
        Transaction response = masterCard
                .charge(new BigDecimal("1.01"))
                .withCurrency("GBP")
                .execute(MERCHANT_CONFIG_NAME);

        assertNotNull(response);
        assertEquals("00", response.getResponseCode());
    }

    @Test
    public void chargeCard_WithDefaultTransactionsEndpoint_ReturnsSuccess() throws ApiException {
        com.global.api.entities.Transaction response = visaCard
                .charge(new BigDecimal("1.01"))
                .withCurrency("GBP")
                .execute();

        assertNotNull(response);
        assertEquals("00", response.getResponseCode());
    }

    @Test
    public void captureTransaction_WithMultiMerchantConfiguration_ReturnsResponse() throws ApiException {
        com.global.api.entities.Transaction authorization = masterCard
                .authorize(new BigDecimal("1.01"))
                .withCurrency("USD")
                .execute(MMA_ACCOUNT_MERCHANT_CONFIG_NAME);

        com.global.api.entities.Transaction response = authorization.capture(new BigDecimal("1.01")).execute(MMA_ACCOUNT_MERCHANT_CONFIG_NAME);

        assertNotNull(response);
    }

    @Test
    public void getFileProcessingDetails_WithMultiMerchantConfiguration_ReturnsResponse() {
        GatewayException ex = assertThrows(GatewayException.class, () ->
                new com.global.api.builders.FileProcessingBuilder(FileProcessingActionType.GET_DETAILS)
                        .withResourceId("FPR_971edc6eb0944d8d890dcba7a2a41bea")
                        .execute(MMA_ACCOUNT_MERCHANT_CONFIG_NAME));

        assertEquals("RESOURCE_NOT_FOUND", ex.getResponseCode());
        assertEquals("40118", ex.getResponseText());
        assertTrue(ex.getMessage().contains("/ucp/files/FPR_971edc6eb0944d8d890dcba7a2a41bea"));
    }

    @Test
    public void createInstallment_WithMultiMerchantConfiguration_ReturnsResponse() {
        Installment installment = new Installment();
        installment.setAmount(new BigDecimal("1.01"));
        installment.setCard(new com.global.api.entities.Card());
        installment.setCreditCardData(masterCard);
        installment.setChannel("CNP");
        installment.setCountry("US");
        installment.setCurrency("USD");
        installment.setEntryMode("ECOM");
        installment.setProgram("SIP");
        installment.setReference(UUID.randomUUID().toString());

        GatewayException ex = assertThrows(GatewayException.class,
                () -> InstallmentService.create(installment, MMA_ACCOUNT_MERCHANT_CONFIG_NAME));

        assertTrue(ex.getResponseCode().equals("ACTION_NOT_AUTHORIZED") || ex.getResponseCode().equals("SYSTEM_ERROR_DOWNSTREAM"));
        assertTrue(ex.getMessage() != null && (
                ex.getMessage().toLowerCase(Locale.ROOT).contains("not authorized")
                        || ex.getMessage().toLowerCase(Locale.ROOT).contains("action")
                        || ex.getMessage().toLowerCase(Locale.ROOT).contains("system")
                        || ex.getMessage().toLowerCase(Locale.ROOT).contains("down stream")
        ));
    }

    @Test
    public void createPayer_WithMultiMerchantConfiguration_ReturnsResponse() throws ApiException {
        Customer customer = new Customer();
        customer.setFirstName("MMA");
        customer.setKey(UUID.randomUUID().toString());
        customer.setLastName("Routing");

        com.global.api.entities.Customer response = RecurringService.create(customer, Customer.class, MMA_ACCOUNT_MERCHANT_CONFIG_NAME);

        assertNotNull(response);
    }

    @Test
    public void getTransactionDetail_WithMultiMerchantConfiguration_ReturnsResponse() throws ApiException {
        com.global.api.entities.Transaction authorization = masterCard
                .authorize(new BigDecimal("1.01"))
                .withCurrency("USD")
                .execute(MMA_ACCOUNT_MERCHANT_CONFIG_NAME);

        com.global.api.entities.TransactionSummary response = ReportingService.transactionDetail(authorization.getTransactionId())
                .execute(MMA_ACCOUNT_MERCHANT_CONFIG_NAME);

        assertNotNull(response);
    }

    @Test
    public void checkThreeDSecureEnrollment_WithMultiMerchantConfiguration_ReturnsResponse() throws ApiException {
        com.global.api.entities.ThreeDSecure response = Secure3dService.checkEnrollment(visaCard)
                .withAmount(new BigDecimal("1.01"))
                .withCurrency("USD")
                .execute(MMA_ACCOUNT_MERCHANT_CONFIG_NAME);

        assertNotNull(response);
    }

    @Test
    public void assessFraudRisk_WithMultiMerchantConfiguration_ReturnsResponse() {
        BrowserData browserData = new BrowserData();
        browserData.setAcceptHeader("text/html,application/xhtml+xml");
        browserData.setColorDepth(ColorDepth.TwentyFourBit);
        browserData.setIpAddress("123.123.123.123");
        browserData.setJavaEnabled(true);
        browserData.setLanguage("en");
        browserData.setChallengeWindowSize(ChallengeWindowSize.Windowed_600x400);
        browserData.setTimezone("0");
        browserData.setUserAgent("Mozilla/5.0");

        GatewayException ex = assertThrows(GatewayException.class, () ->
                FraudService.RiskAssess(visaCard)
                        .WithAmount(new BigDecimal("1.01"))
                        .WithCurrency("USD")
                        .WithAuthenticationSource(AuthenticationSource.Browser)
                        .WithBrowserData(browserData)
                        .execute(MMA_ACCOUNT_MERCHANT_CONFIG_NAME));

        assertTrue(ex.getResponseCode().equals("ACTION_NOT_AUTHORIZED") || ex.getResponseCode().equals("SYSTEM_ERROR_DOWNSTREAM"));
        assertTrue(ex.getMessage() != null && (
                ex.getMessage().toLowerCase(Locale.ROOT).contains("not authorized")
                        || ex.getMessage().toLowerCase(Locale.ROOT).contains("action")
                        || ex.getMessage().toLowerCase(Locale.ROOT).contains("system")
                        || ex.getMessage().toLowerCase(Locale.ROOT).contains("down stream")
        ));
    }

    @Test
    public void chargeCard_WithMultiMerchantTransactionsEndpoint_MissingCurrency_ThrowsBuilderException() {
        BuilderException ex = assertThrows(BuilderException.class,
                () -> masterCard.charge(new BigDecimal("1.01")).execute(MMA_ACCOUNT_MERCHANT_CONFIG_NAME));

        assertTrue(ex.getMessage().toLowerCase(Locale.ROOT).contains("currency") && ex.getMessage().toLowerCase(Locale.ROOT).contains("null"));
    }

    @Test
    public void chargeCard_WithMultiMerchantTransactionsEndpoint_MerchantNotUnderMmaAccount_ThrowsGatewayException() throws ApiException {
        GpApiConfig invalidConfig = gpApiSetup(PARTNER_APP_ID, PARTNER_APP_KEY, Channel.CardNotPresent);
        invalidConfig.setMerchantManagementAccountID(MMA_ACCOUNT_ID);
        invalidConfig.setMerchantId("MER_20c2b3fcfedd484e9c3723347db46b71");
        ServicesContainer.configureService(invalidConfig, "invalidMmaMerchant");

        GatewayException ex = assertThrows(GatewayException.class, () ->
                masterCard
                        .charge(new BigDecimal("1.01"))
                        .withCurrency("USD")
                        .execute("invalidMmaMerchant"));

        assertEquals("INVALID_REQUEST_DATA", ex.getResponseCode());
        assertEquals("40041", ex.getResponseText());
        assertTrue(ex.getMessage().contains("Merchant configuration does not exist"));
    }

    @Test
    public void chargeCard_WithMerchantTransactionsEndpoint_MissingCurrency_ThrowsBuilderException() {
        BuilderException ex = assertThrows(BuilderException.class,
                () -> masterCard.charge(new BigDecimal("1.01")).execute(MERCHANT_CONFIG_NAME));

        assertTrue(ex.getMessage().toLowerCase(Locale.ROOT).contains("currency") && ex.getMessage().toLowerCase(Locale.ROOT).contains("null"));
    }

    @Test
    public void chargeCard_WithDefaultTransactionsEndpoint_MissingCurrency_ThrowsBuilderException() {
        BuilderException ex = assertThrows(BuilderException.class,
                () -> masterCard.charge(new BigDecimal("1.01")).execute());

        assertTrue(ex.getMessage().toLowerCase(Locale.ROOT).contains("currency") && ex.getMessage().toLowerCase(Locale.ROOT).contains("null"));
    }

    @Test
    public void chargeCard_WithMerchantTransactionsEndpoint_InvalidMerchantId_ThrowsGatewayException() throws ApiException {
        GpApiConfig invalidConfig = gpApiSetup(MERCHANT_SCOPED_APP_ID, MERCHANT_SCOPED_APP_KEY, Channel.CardPresent);
        invalidConfig.setMerchantId("MER_20c2b3fcfedd484e9c3723347db56b71");
        invalidConfig.setCountry("US");
        AccessTokenInfo accessTokenInfo = new AccessTokenInfo();
        accessTokenInfo.setTransactionProcessingAccountName(MERCHANT_SCOPED_ACCOUNT_NAME);
        invalidConfig.setAccessTokenInfo(accessTokenInfo);
        ServicesContainer.configureService(invalidConfig, "invalidMerchant");

        GatewayException ex = assertThrows(GatewayException.class, () ->
                masterCard
                        .charge(new BigDecimal("1.01"))
                        .withCurrency("GBP")
                        .execute("invalidMerchant"));

        assertEquals("INVALID_REQUEST_DATA", ex.getResponseCode());
        assertEquals("40041", ex.getResponseText());
        assertTrue(ex.getMessage().contains("Merchant configuration does not exist"));
    }
}
