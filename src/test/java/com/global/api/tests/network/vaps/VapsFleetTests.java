package com.global.api.tests.network.vaps;

import com.global.api.ServicesContainer;
import com.global.api.entities.Address;
import com.global.api.entities.BatchSummary;
import com.global.api.entities.Transaction;
import com.global.api.entities.enums.AddressType;
import com.global.api.entities.enums.EntryMethod;
import com.global.api.entities.enums.Host;
import com.global.api.entities.enums.HostError;
import com.global.api.entities.exceptions.ApiException;
import com.global.api.entities.exceptions.GatewayTimeoutException;
import com.global.api.entities.exceptions.UnsupportedTransactionException;
import com.global.api.network.elements.DE63_ProductData;
import com.global.api.network.entities.FleetData;
import com.global.api.network.entities.NtsData;
import com.global.api.network.entities.PriorMessageInformation;
import com.global.api.network.entities.ProductData;
import com.global.api.network.enums.*;
import com.global.api.paymentMethods.CreditCardData;
import com.global.api.paymentMethods.CreditTrackData;
import com.global.api.serviceConfigs.AcceptorConfig;
import com.global.api.serviceConfigs.NetworkGatewayConfig;
import com.global.api.services.BatchService;
import com.global.api.services.NetworkService;
import com.global.api.tests.BatchProvider;
import com.global.api.tests.StanGenerator;
import com.global.api.tests.testdata.TestCards;
import org.junit.FixMethodOrder;
import org.junit.Ignore;
import org.junit.Test;
import org.junit.runners.MethodSorters;

import java.math.BigDecimal;
import java.util.HashMap;

import static org.junit.Assert.*;

@FixMethodOrder(MethodSorters.NAME_ASCENDING)
public class VapsFleetTests {
    private CreditCardData card;
    private CreditTrackData track;
    private ProductData productData;
    private FleetData fleetData;
    private AcceptorConfig acceptorConfig;
    NetworkGatewayConfig config;

    public VapsFleetTests() throws ApiException {
        acceptorConfig = new AcceptorConfig();

        // data code values
        acceptorConfig.setCardDataInputCapability(CardDataInputCapability.ContactlessEmv_ContactEmv_MagStripe_KeyEntry);
        acceptorConfig.setTerminalOutputCapability(TerminalOutputCapability.Printing_Display);
        acceptorConfig.setCardHolderAuthenticationCapability(CardHolderAuthenticationCapability.PIN);


        // hardware software config values
        acceptorConfig.setHardwareLevel("S1");
        acceptorConfig.setSoftwareLevel("21205710");

        // pos configuration values
        acceptorConfig.setSupportsPartialApproval(true);
        acceptorConfig.setSupportsShutOffAmount(true);
        acceptorConfig.setSupportsReturnBalance(true);
        acceptorConfig.setSupportsDiscoverNetworkReferenceId(true);
        acceptorConfig.setSupportsAvsCnvVoidReferrals(true);
        acceptorConfig.setSupportedEncryptionType(EncryptionType.TEP2);
        acceptorConfig.setSupportWexAvailableProducts(true);
        acceptorConfig.setSupportsEmvPin(true);
//      DE48-33.7 & DE48-33.8
        acceptorConfig.setSupportVisaFleet2dot0(PurchaseType.Fuel);
        acceptorConfig.setSupportTerminalPurchaseRestriction(PurchaseRestrictionCapability.NOCHIIPANDHOSTBASEDPRODUCTRESTRICTION);
//      DE62.NPC 11
        acceptorConfig.setCapableVisaFleetTwoPointO(false);

        // gateway config
        NetworkGatewayConfig config = new NetworkGatewayConfig();
        config.setPrimaryEndpoint("test.txns-c.secureexchange.net");
        config.setPrimaryPort(15031);
        config.setSecondaryEndpoint("test.txns.secureexchange.net");
        config.setSecondaryPort(15031);
        config.setCompanyId("0044");
        config.setTerminalId("0000912197711");
        config.setAcceptorConfig(acceptorConfig);
        config.setEnableLogging(true);
        config.setStanProvider(StanGenerator.getInstance());
        config.setBatchProvider(BatchProvider.getInstance());

        ServicesContainer.configureService(config);

//        config.setMerchantType("5542");
//        ServicesContainer.configureService(config, "ICR");

        // MASTERCARD FLEET
        card = TestCards.MasterCardFleetManual(true, true);
        track = TestCards.MasterCardFleetSwipe();

        // VOYAGER FLEET
//        card = TestCards.VoyagerManual(true, true);
//        track = TestCards.VoyagerSwipe();

        fleetData = new FleetData();
//        fleetData.setServicePrompt("00");
        fleetData.setOdometerReading("111");
        fleetData.setDriverId("11411");

        productData = new ProductData(ServiceLevel.FullServe, ProductCodeSet.GlobalPayments);
        productData.addNonFuel(ProductCode.Filters, UnitOfMeasure.Gallons, 1, 10);

        // VISA
//        card = TestCards.VisaFleetManual(true, true);
//        track = TestCards.VisaFleetSwipe();
    }

    @Test
    public void test_000_batch_close() throws ApiException {
        BatchSummary summary = BatchService.closeBatch();
        assertNotNull(summary);
        assertTrue(summary.isBalanced());
    }

    @Test
    public void test_001_manual_authorization() throws ApiException {

        Transaction response = card.authorize(new BigDecimal(10), true)
                .withCurrency("USD")
                .withFee(FeeType.TransactionFee, new BigDecimal(1))
                .withFleetData(fleetData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1100", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("101", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    @Test
    public void test_001_manual_VisaFleet_authorization() throws ApiException {
        card = TestCards.VisaFleetManual(true, true);
        track = TestCards.VisaFleetSwipe();

        Transaction response = card.authorize(new BigDecimal(10), true)
                .withCurrency("USD")
                .withFee(FeeType.TransactionFee, new BigDecimal(1))
                .withFleetData(fleetData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1100", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("101", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    @Test
    public void test_002_manual_sale_27_PDF0() throws ApiException {
        card = TestCards.VisaFleetManual(true, true);

        ProductData productData = new ProductData(ServiceLevel.SelfServe, ProductCodeSet.GlobalPayments, ProductDataFormat.GlobalPaymentsStandardFormat);
        productData.addFuel(ProductCode.Regular_Leaded, UnitOfMeasure.Gallons, new BigDecimal("11.12"), new BigDecimal("10.00"), new BigDecimal("111.2"));
        productData.addNonFuel(ProductCode.Batteries, UnitOfMeasure.Units, new BigDecimal("5.12"), new BigDecimal("5.00"), new BigDecimal("21.2"));

        Transaction response = card.charge(new BigDecimal("111.2"))
                .withCurrency("USD")
                .withFleetData(fleetData)
                .withProductData(productData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1200", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("200", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    @Test
    public void test_002_manual_sale_VisaFleet_PDF0() throws ApiException {
        card = TestCards.VisaFleetManual(true, true);
        track = TestCards.VisaFleetSwipe();

        ProductData productData = new ProductData(ServiceLevel.SelfServe, ProductCodeSet.GlobalPayments, ProductDataFormat.GlobalPaymentsStandardFormat);
        productData.addFuel(ProductCode.Regular_Leaded, UnitOfMeasure.Gallons, new BigDecimal("11.12"), new BigDecimal("10.00"), new BigDecimal("111.2"));
        productData.addNonFuel(ProductCode.Batteries, UnitOfMeasure.Units, new BigDecimal("5.12"), new BigDecimal("5.00"), new BigDecimal("21.2"));
        productData.addNonFuel(ProductCode.Lamps, UnitOfMeasure.Kilograms, new BigDecimal("15.12"), new BigDecimal("21.00"), new BigDecimal("14.2"));
        productData.addNonFuel(ProductCode.Cigarettes_Tobacco, UnitOfMeasure.Quarts, new BigDecimal("5.12"), new BigDecimal("5.00"), new BigDecimal("12.2"));

        Transaction response = card.charge(new BigDecimal("111.2"))
                .withCurrency("USD")
                .withFleetData(fleetData)
                .withProductData(productData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1200", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("200", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    @Test
    public void test_002_manual_sale_5_PCS2() throws ApiException {
        ProductData productData = new ProductData(ServiceLevel.FullServe, ProductCodeSet.IssuerSpecific);
        productData.add("01", UnitOfMeasure.Gallons, new BigDecimal("11.1234"), new BigDecimal("1.1789"), new BigDecimal("13.11"));

        Transaction response = card.charge(new BigDecimal(13.11))
                .withCurrency("USD")
                .withProductData(productData)
                .withFleetData(fleetData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1200", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("200", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    @Test
    public void test_001_manual_authorization_completion_VisaFleet() throws ApiException {
        card = TestCards.VisaFleetManual(true, true);
        track = TestCards.VisaFleetSwipe();
        fleetData.setOdometerReading("111");
        fleetData.setDriverId("11411");

        Transaction preRresponse = track.authorize(new BigDecimal(10), true)
                .withCurrency("USD")
                .withFleetData(fleetData)
                .withFee(FeeType.TransactionFee, new BigDecimal(1))
                .execute();
        assertNotNull(preRresponse);

        // check message data
        PriorMessageInformation pmi = preRresponse.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1100", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("101", pmi.getFunctionCode());

        // check response
        assertEquals("000", preRresponse.getResponseCode());

        Transaction response = preRresponse.preAuthCompletion(new BigDecimal(10))
                .withCurrency("USD")
                .withProductData(productData)
                .withFleetData(fleetData)
                .execute();
        assertNotNull(response);

        // check message data
        pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1220", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("201", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    @Test
    public void test_003_swipe_refund() throws ApiException {
        Transaction response = track.refund(new BigDecimal(10))
                .withCurrency("USD")
                .withFleetData(fleetData)
                .withProductData(productData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1220", pmi.getMessageTransactionIndicator());
        assertEquals("200009", pmi.getProcessingCode());
        assertEquals("200", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());

        Transaction forced = NetworkService.forcedRefund(response.getTransactionToken())
                .execute();
    }

    @Test
    public void test_003_swipe_refund_by_transaction() throws ApiException {
        Transaction saleResponse = track.charge(new BigDecimal("10"))
                .withCurrency("USD")
                .withFleetData(fleetData)
                .withProductData(productData)
                .execute();
        assertNotNull(saleResponse);
        assertEquals("000", saleResponse.getResponseCode());

        Transaction refundResponse = saleResponse.refund(new BigDecimal("10"))
                .withCurrency("USD")
                .withFleetData(fleetData)
                .withProductData(productData)
                .execute();
        assertNotNull(refundResponse);

        HashMap<CardIssuerEntryTag, String> issuerData = refundResponse.getIssuerData();
        if (issuerData != null) {
            assertTrue(issuerData.containsKey(CardIssuerEntryTag.SwipeIndicator));
            assertNotEquals("0", issuerData.get(CardIssuerEntryTag.SwipeIndicator));
        }
        assertEquals("000", refundResponse.getResponseCode());
    }

    @Test
    public void test_003_swipe_refund_by_rebuilt_transaction() throws ApiException {
        Transaction saleResponse = track.charge(new BigDecimal("10"))
                .withCurrency("USD")
                .withFleetData(fleetData)
                .withProductData(productData)
                .execute();
        assertNotNull(saleResponse);
        assertEquals("000", saleResponse.getResponseCode());

        Transaction rebuild = Transaction.fromBuilder()
                .withAmount(new BigDecimal("10"))
                .withNtsData(saleResponse.getNtsData())
                .withAuthorizationCode(saleResponse.getAuthorizationCode())
                .withPaymentMethod(track)
                .withSystemTraceAuditNumber(saleResponse.getSystemTraceAuditNumber())
                .withProcessingCode(saleResponse.getProcessingCode())
                .withAcquirerId(saleResponse.getAcquiringInstitutionId())
                .withTransactionTime(saleResponse.getOriginalTransactionTime())
                .build();

        Transaction refundResponse = rebuild.refund(new BigDecimal("10"))
                .withCurrency("USD")
                .withFleetData(fleetData)
                .withProductData(productData)
                .execute();
        assertNotNull(refundResponse);

        HashMap<CardIssuerEntryTag, String> issuerData = refundResponse.getIssuerData();
        if (issuerData != null) {
            assertTrue(issuerData.containsKey(CardIssuerEntryTag.SwipeIndicator));
            assertNotEquals("0", issuerData.get(CardIssuerEntryTag.SwipeIndicator));
        }
        assertEquals("000", refundResponse.getResponseCode());
    }

    @Test
    public void test_004_swipe_stand_in_capture() throws ApiException {
        ProductData productData = new ProductData(ServiceLevel.FullServe, ProductCodeSet.IssuerSpecific);
        productData.add("01", UnitOfMeasure.Gallons, new BigDecimal(1), new BigDecimal(10), new BigDecimal(10));

        Transaction transaction = Transaction.fromNetwork(
                new BigDecimal(10),
                "TYPE04",
                new NtsData(FallbackCode.Received_IssuerTimeout, AuthorizerCode.Host_Authorized),
                track
        );

        Transaction response = transaction.capture(new BigDecimal(10))
                .withCurrency("USD")
                .withProductData(productData)
                .withFleetData(fleetData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1220", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("201", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    @Test
    public void test_005_swipe_voice_capture() throws ApiException {
        Transaction transaction = Transaction.fromNetwork(
                new BigDecimal(10),
                "TYPE04",
                new NtsData(FallbackCode.None, AuthorizerCode.Voice_Authorized),
                track
        );

        ProductData productData = new ProductData(ServiceLevel.FullServe, ProductCodeSet.IssuerSpecific);
        productData.add("01", UnitOfMeasure.Gallons, new BigDecimal(1), new BigDecimal(10), new BigDecimal(10));

        Transaction response = transaction.capture(new BigDecimal(10))
                .withCurrency("USD")
                .withProductData(productData)
                .withFleetData(fleetData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1220", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("201", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    @Test
    public void test_006_swipe_void() throws ApiException {
        ProductData productData = new ProductData(ServiceLevel.FullServe, ProductCodeSet.IssuerSpecific);
        productData.add("01", UnitOfMeasure.Gallons, new BigDecimal(1), new BigDecimal(10), new BigDecimal(10));

        Transaction sale = track.charge(new BigDecimal(12))
                .withCurrency("USD")
                .withProductData(productData)
                .withFleetData(fleetData)
                .execute();
        assertNotNull(sale);
        assertEquals("000", sale.getResponseCode());
        assertNotNull(sale.getReferenceNumber());

        Transaction response = sale.voidTransaction()
                .withReferenceNumber(sale.getReferenceNumber())
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1420", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("441", pmi.getFunctionCode());
        assertEquals("4351", pmi.getMessageReasonCode());

        // check response
        assertEquals("400", response.getResponseCode());
    }

    @Test(expected = GatewayTimeoutException.class) @Ignore
    public void test_007_swipe_reverse_sale() throws ApiException {
        track.charge(new BigDecimal(10))
                .withCurrency("USD")
                .withSimulatedHostErrors(Host.Primary, HostError.Timeout)
                .execute();
    }

    @Test
    public void test_008_ICR_authorization() throws ApiException {
        card = TestCards.MasterCardFleetManual(true, true);
        track = TestCards.MasterCardFleetSwipe();
        Transaction response = track.authorize(new BigDecimal(1), true)
                .withCurrency("USD")
                .withFleetData(fleetData)
                .execute("ICR");
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1100", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("101", pmi.getFunctionCode());

        // check response
        assertEquals(response.getResponseMessage(), "000", response.getResponseCode());

        // partial approval cancellation
        Transaction reversal = response.cancel()
                .withReferenceNumber(response.getReferenceNumber())
                .execute();
        assertNotNull(reversal);

        pmi = reversal.getMessageInformation();
        assertEquals("1420", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("441", pmi.getFunctionCode());
        assertEquals("4352", pmi.getMessageReasonCode());

        assertEquals(reversal.getResponseMessage(), "400", reversal.getResponseCode());

        // test_009
/*        ProductData productData = new ProductData(ServiceLevel.FullServe, ProductCodeSet.IssuerSpecific);
        productData.add("01", UnitOfMeasure.Gallons, new BigDecimal(1), new BigDecimal(10), new BigDecimal(10));

        Transaction captureResponse = response.capture(new BigDecimal(12))
                .withCurrency("USD")
                .withProductData(productData)
                .withFleetData(fleetData)
                .execute("ICR");
        assertNotNull(captureResponse);

        // check message data
        pmi = captureResponse.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1220", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("202", pmi.getFunctionCode());

        // check response
        assertEquals("000", captureResponse.getResponseCode());*/
    }

    //void of partial approval
    @Test
    public void test_000_credit_VISAFleet_Void_partial_approval() throws ApiException {
        card = TestCards.VisaFleetManual(true, true);
        track = TestCards.VisaFleetSwipe();
        ProductData productData = new ProductData(ServiceLevel.FullServe, ProductCodeSet.Conexxus_3_Digit);
        productData.add("014", UnitOfMeasure.Gallons, new BigDecimal(1), new BigDecimal(10), new BigDecimal(10));

        Transaction response = track.charge(new BigDecimal("40"))
                .withCurrency("USD")
                .withProductData(productData)
                .withFleetData(fleetData)
                .execute();
        assertNotNull(response);
        assertEquals("002", response.getResponseCode());
        assertNotNull(response.getAuthorizedAmount());

        BigDecimal authorizedAmount = response.getAuthorizedAmount();
        assertNotEquals(new BigDecimal("40"), authorizedAmount);

        Transaction voidResponse = response.voidTransaction(authorizedAmount)
                .withCurrency("USD")
                .withReferenceNumber(response.getReferenceNumber())
                .withCustomerInitiated(true)
                .withPartialApproval(true)
                .execute();
        assertNotNull(voidResponse);

        PriorMessageInformation pmi = voidResponse.getMessageInformation();
        assertNotNull(pmi);
        // check message data
        assertEquals("1420", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("441", pmi.getFunctionCode());
        assertEquals("4353", pmi.getMessageReasonCode());

        // check response
        assertEquals("400", voidResponse.getResponseCode());
    }

    @Test
    public void test_000_credit_MC_Void_partial_approval() throws ApiException {
        card = TestCards.MasterCardFleetManual(true, true);
        track = TestCards.MasterCardFleetSwipe();

        fleetData.setOdometerReading("000004");
        fleetData.setDriverId("123456");
        fleetData.setVehicleNumber("005365");
        fleetData.setServicePrompt("00");

        ProductData productData = new ProductData(ServiceLevel.FullServe, ProductCodeSet.IssuerSpecific);
        productData.addFuel("02", UnitOfMeasure.Gallons, new BigDecimal(1), new BigDecimal(10), new BigDecimal(10));
        productData.addNonFuel("28", UnitOfMeasure.Kilograms, new BigDecimal(1), new BigDecimal(5), new BigDecimal(5));

        Transaction response = track.charge(new BigDecimal("15"))
                .withCurrency("USD")
                .withProductData(productData)
                .withFleetData(fleetData)
                .execute();
        assertNotNull(response);
        assertEquals("002", response.getResponseCode());
        assertNotNull(response.getAuthorizedAmount());

        BigDecimal authorizedAmount = response.getAuthorizedAmount();
        assertNotEquals(new BigDecimal("40"), authorizedAmount);

        Transaction voidResponse = response.voidTransaction(authorizedAmount)
                .withCurrency("USD")
                .withReferenceNumber(response.getReferenceNumber())
                .withCustomerInitiated(true)
                .withPartialApproval(true)
                .execute();
        assertNotNull(voidResponse);

        PriorMessageInformation pmi = voidResponse.getMessageInformation();
        assertNotNull(pmi);
        // check message data
        assertEquals("1420", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("441", pmi.getFunctionCode());
        assertEquals("4353", pmi.getMessageReasonCode());

        // check response
        assertEquals("400", voidResponse.getResponseCode());
    }

    @Test
    public void test_009_swipe_sale_product_01() throws ApiException {
        ProductData productData = new ProductData(ServiceLevel.FullServe, ProductCodeSet.IssuerSpecific);
        productData.addFuel("01", UnitOfMeasure.Gallons, new BigDecimal(1), new BigDecimal(10), new BigDecimal(10));

        Transaction response = track.charge(new BigDecimal(10))
                .withCurrency("USD")
                .withProductData(productData)
                .withFleetData(fleetData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1200", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("200", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    //Visa fleet with more than 6 products
    @Test
    public void test_010_swipe_sale_product_02_VisaFleet() throws ApiException {
        card = TestCards.VisaFleetManual(true, true);
        track = TestCards.VisaFleetSwipe();
        ProductData productData = new ProductData(ServiceLevel.Other_NonFuel, ProductCodeSet.IssuerSpecific);
        productData.addFuel(ProductCode.Unleaded_Gas, UnitOfMeasure.Gallons, new BigDecimal("1.99"), new BigDecimal("3.87"), new BigDecimal("478.99"));
        productData.addNonFuel(ProductCode.UNLEADED_ETHANOL, UnitOfMeasure.Units, new BigDecimal("0005"), new BigDecimal("0.33"), new BigDecimal("1.65"));
        productData.addNonFuel(ProductCode.UNLEADED_PLUS_ETHANOL, UnitOfMeasure.Units, new BigDecimal("0002"), new BigDecimal("0.66"), new BigDecimal("1.32"));
        productData.addNonFuel(ProductCode.SUPER_UNLEADED_ETHANOL, UnitOfMeasure.Units, new BigDecimal("0002"), new BigDecimal("0.66"), new BigDecimal("1.32"));
        productData.addNonFuel(ProductCode.BIODIESEL, UnitOfMeasure.Units, new BigDecimal("0002"), new BigDecimal("0.66"), new BigDecimal("1.32"));
        productData.addNonFuel(ProductCode.Car_Wash, UnitOfMeasure.Units,  new BigDecimal("0001"), new BigDecimal("0.66"), new BigDecimal("1.32"));
        productData.addNonFuel(ProductCode.Brake_Service, UnitOfMeasure.Units, new BigDecimal("0001"), new BigDecimal("0.66"), new BigDecimal("1.32"));
        productData.addNonFuel(ProductCode.Tires, UnitOfMeasure.Units, new BigDecimal("1"), new BigDecimal("12.74"), new BigDecimal("12.74"));

        Transaction response = track.authorize(new BigDecimal(10), true)
                .withCurrency("USD")
                .withProductData(productData)
                .withFleetData(fleetData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1100", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("101", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    //5 NF and 0F Product
    @Test
    public void test_010_swipe_sale_product_02_VisaFleet_5NF() throws ApiException {
        card = TestCards.VisaFleetManual(true, true);
        track = TestCards.VisaFleetSwipe();
        ProductData productData = new ProductData(ServiceLevel.Other_NonFuel, ProductCodeSet.IssuerSpecific);
        productData.addFuel(ProductCode.UNLEADED_ETHANOL, UnitOfMeasure.Units, new BigDecimal("0005"), new BigDecimal("0.33"), new BigDecimal("1.65"));
        productData.addNonFuel(ProductCode.UNLEADED_PLUS_ETHANOL, UnitOfMeasure.Units, new BigDecimal("0002"), new BigDecimal("0.66"), new BigDecimal("1.32"));
        productData.addNonFuel(ProductCode.SUPER_UNLEADED_ETHANOL, UnitOfMeasure.Units, new BigDecimal("0002"), new BigDecimal("0.66"), new BigDecimal("1.32"));
        productData.addNonFuel(ProductCode.BIODIESEL, UnitOfMeasure.Units, new BigDecimal("0002"), new BigDecimal("0.66"), new BigDecimal("1.32"));
        productData.addNonFuel(ProductCode.Car_Wash, UnitOfMeasure.Units,  new BigDecimal("0001"), new BigDecimal("0.66"), new BigDecimal("1.32"));

        Transaction response = track.authorize(new BigDecimal(10), true)
                .withCurrency("USD")
                .withProductData(productData)
                .withFleetData(fleetData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1100", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("101", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    @Test
    public void test_010_swipe_sale_product_02_VisaFleet_1F6NF() throws ApiException {
        card = TestCards.VisaFleetManual(true, true);
        track = TestCards.VisaFleetSwipe();
        ProductData productData = new ProductData(ServiceLevel.Other_NonFuel, ProductCodeSet.IssuerSpecific);
        productData.add(ProductCode.Unleaded_Gas, UnitOfMeasure.Gallons, new BigDecimal("1.99"), new BigDecimal("3.87"), new BigDecimal("478.99"));
        productData.add(ProductCode.UNLEADED_ETHANOL, UnitOfMeasure.Units, new BigDecimal("0005"), new BigDecimal("0.33"), new BigDecimal("121.65"));
        productData.add(ProductCode.UNLEADED_PLUS_ETHANOL, UnitOfMeasure.Units, new BigDecimal("0002"), new BigDecimal("0.66"), new BigDecimal("111.32"));
        productData.add(ProductCode.SUPER_UNLEADED_ETHANOL, UnitOfMeasure.Units, new BigDecimal("0002"), new BigDecimal("0.66"), new BigDecimal("1.32"));
        productData.add(ProductCode.BIODIESEL, UnitOfMeasure.Units, new BigDecimal("0002"), new BigDecimal("0.66"), new BigDecimal("1.32"));
        productData.add(ProductCode.Car_Wash, UnitOfMeasure.Units, new BigDecimal("0001"), new BigDecimal("0.66"), new BigDecimal("1.32"));
        productData.add(ProductCode.Brake_Service, UnitOfMeasure.Units, new BigDecimal("0001"), new BigDecimal("0.66"), new BigDecimal("1.32"));

        Transaction response = track.authorize(new BigDecimal(10), true)
                .withCurrency("USD")
                .withProductData(productData)
                .withFleetData(fleetData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1100", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("101", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    @Test
    public void test_011_swipe_sale_mc_product_03() throws ApiException {
        ProductData productData = new ProductData(ServiceLevel.FullServe, ProductCodeSet.IssuerSpecific);
        productData.add(ProductCode.Unleaded_Gas, UnitOfMeasure.Gallons, new BigDecimal(1), new BigDecimal(10), new BigDecimal(10));

        Transaction response = track.charge(new BigDecimal(10))
                .withCurrency("USD")
                .withProductData(productData)
                .withFleetData(fleetData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1200", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("200", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    //unleaded
    @Test
    public void test_012_swipe_sale_voyager_product_04() throws ApiException {
        fleetData.setOdometerReading("111");
        fleetData.setDriverId("11411");
        ProductData productData = new ProductData(ServiceLevel.FullServe, ProductCodeSet.IssuerSpecific);
        productData.addFuel("04", UnitOfMeasure.Gallons, new BigDecimal(1), new BigDecimal(10), new BigDecimal(10));

        Transaction response = track.charge(new BigDecimal(10))
                .withCurrency("USD")
                .withProductData(productData)
                .withFleetData(fleetData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1200", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("200", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    @Test
    public void test_013_swipe_sale_voyager_product_09() throws ApiException {
        ProductData productData = new ProductData(ServiceLevel.FullServe, ProductCodeSet.IssuerSpecific);
        productData.add("09", UnitOfMeasure.Quarts, new BigDecimal(1), new BigDecimal(10), new BigDecimal(10));

        Transaction response = track.charge(new BigDecimal(10))
                .withCurrency("USD")
                .withProductData(productData)
                .withFleetData(fleetData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1200", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("200", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    @Test
    public void test_014_swipe_sale_voyager_product_14() throws ApiException {
        ProductData productData = new ProductData(ServiceLevel.FullServe, ProductCodeSet.IssuerSpecific);
        productData.add("14", UnitOfMeasure.Units, new BigDecimal(1), new BigDecimal(10), new BigDecimal(10));

        Transaction response = track.charge(new BigDecimal(10))
                .withCurrency("USD")
                .withProductData(productData)
                .withFleetData(fleetData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1200", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("200", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    @Test
    public void test_015_swipe_sale_mc_product_16() throws ApiException {
        ProductData productData = new ProductData(ServiceLevel.FullServe, ProductCodeSet.IssuerSpecific);
        productData.add("16", UnitOfMeasure.Gallons, new BigDecimal(1), new BigDecimal(10), new BigDecimal(10));

        Transaction response = track.charge(new BigDecimal(10))
                .withCurrency("USD")
                .withProductData(productData)
                .withFleetData(fleetData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1200", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("200", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    @Test
    public void test_016_swipe_sale_voyager_product_23() throws ApiException {
        ProductData productData = new ProductData(ServiceLevel.FullServe, ProductCodeSet.IssuerSpecific);
        productData.add("23", UnitOfMeasure.Units, new BigDecimal(1), new BigDecimal(10), new BigDecimal(10));

        Transaction response = track.charge(new BigDecimal(10))
                .withCurrency("USD")
                .withProductData(productData)
                .withFleetData(fleetData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1200", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("200", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    @Test
    public void test_017_swipe_sale_voyager_product_27() throws ApiException {
        ProductData productData = new ProductData(ServiceLevel.FullServe, ProductCodeSet.IssuerSpecific);
        productData.add("27", UnitOfMeasure.Units, new BigDecimal(1), new BigDecimal(10), new BigDecimal(10));

        Transaction response = track.charge(new BigDecimal(10))
                .withCurrency("USD")
                .withProductData(productData)
                .withFleetData(fleetData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1200", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("200", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    @Test
    public void test_018_swipe_sale_mc_product_30() throws ApiException {
        ProductData productData = new ProductData(ServiceLevel.FullServe, ProductCodeSet.IssuerSpecific);
        productData.add("30", UnitOfMeasure.Quarts, new BigDecimal(1), new BigDecimal(10), new BigDecimal(10));

        Transaction response = track.charge(new BigDecimal(10))
                .withCurrency("USD")
                .withProductData(productData)
                .withFleetData(fleetData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1200", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("200", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    @Test
    public void test_019_swipe_sale_voyager_product_33() throws ApiException {
        ProductData productData = new ProductData(ServiceLevel.FullServe, ProductCodeSet.IssuerSpecific);
        productData.add("33", UnitOfMeasure.Units, new BigDecimal(1), new BigDecimal(10), new BigDecimal(10));

        Transaction response = track.charge(new BigDecimal(10))
                .withCurrency("USD")
                .withProductData(productData)
                .withFleetData(fleetData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1200", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("200", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    @Test
    public void test_020_swipe_sale_product_39() throws ApiException {
        ProductData productData = new ProductData(ServiceLevel.FullServe, ProductCodeSet.IssuerSpecific);
        productData.add(ProductCode.Regular_Leaded, UnitOfMeasure.OtherOrUnknown, new BigDecimal(1), new BigDecimal(10), new BigDecimal(10));

        Transaction response = track.charge(new BigDecimal(10))
                .withCurrency("USD")
                .withProductData(productData)
                .withFleetData(fleetData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1200", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("200", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    @Test
    public void test_021_swipe_sale_mc_product_41() throws ApiException {
        ProductData productData = new ProductData(ServiceLevel.FullServe, ProductCodeSet.IssuerSpecific);
        productData.add("41", UnitOfMeasure.Units, new BigDecimal(1), new BigDecimal(10), new BigDecimal(10));

        Transaction response = track.charge(new BigDecimal(10))
                .withCurrency("USD")
                .withProductData(productData)
                .withFleetData(fleetData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1200", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("200", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    //Motor Oil
    @Test
    public void test_022_swipe_sale_mc_product_45() throws ApiException {

        fleetData.setOdometerReading("111");
        fleetData.setDriverId("11411");
        ProductData productData = new ProductData(ServiceLevel.FullServe, ProductCodeSet.IssuerSpecific);
        productData.add("30", UnitOfMeasure.Units, new BigDecimal(1), new BigDecimal(10), new BigDecimal(10));

        Transaction response = track.charge(new BigDecimal(10))
                .withCurrency("USD")
                .withProductData(productData)
                .withFleetData(fleetData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1200", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("200", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    @Test
    public void test_023_swipe_sale_voyager_product_59() throws ApiException {
        ProductData productData = new ProductData(ServiceLevel.FullServe, ProductCodeSet.IssuerSpecific);
        productData.add("59", UnitOfMeasure.Gallons, new BigDecimal(1), new BigDecimal(10), new BigDecimal(10));

        Transaction response = track.charge(new BigDecimal(10))
                .withCurrency("USD")
                .withProductData(productData)
                .withFleetData(fleetData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1200", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("200", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    @Test
    public void test_024_swipe_sale_mc_product_79() throws ApiException {
        ProductData productData = new ProductData(ServiceLevel.FullServe, ProductCodeSet.IssuerSpecific);
        productData.add("79", UnitOfMeasure.Units, new BigDecimal(1), new BigDecimal(10), new BigDecimal(10));

        Transaction response = track.charge(new BigDecimal(10))
                .withCurrency("USD")
                .withProductData(productData)
                .withFleetData(fleetData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1200", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("200", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    @Test
    public void test_025_swipe_sale_mc_product_99() throws ApiException {
        ProductData productData = new ProductData(ServiceLevel.FullServe, ProductCodeSet.IssuerSpecific);
        productData.add("99", UnitOfMeasure.OtherOrUnknown, new BigDecimal(1), new BigDecimal(10), new BigDecimal(10));

        Transaction response = track.charge(new BigDecimal(10))
                .withCurrency("USD")
                .withProductData(productData)
                .withFleetData(fleetData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1200", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("200", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    @Test
    public void test_026_swipe_sale_mc_product_all() throws ApiException {
        ProductData productData = new ProductData(ServiceLevel.FullServe, ProductCodeSet.IssuerSpecific);
        productData.add("01", UnitOfMeasure.Gallons, new BigDecimal(1), new BigDecimal(10), new BigDecimal(10));
        productData.add("59", UnitOfMeasure.Kilograms, new BigDecimal(1), new BigDecimal(10), new BigDecimal(10));
        productData.add("09", UnitOfMeasure.Quarts, new BigDecimal(1), new BigDecimal(10), new BigDecimal(10));
        productData.add("27", UnitOfMeasure.Units, new BigDecimal(1), new BigDecimal(10), new BigDecimal(10));
        productData.add("23", UnitOfMeasure.Liters, new BigDecimal(1), new BigDecimal(10), new BigDecimal(10));
        productData.add("14", UnitOfMeasure.OtherOrUnknown, new BigDecimal(1), new BigDecimal(10), new BigDecimal(10));

        Transaction response = track.charge(new BigDecimal(70))
                .withCurrency("USD")
                .withProductData(productData)
                .withFleetData(fleetData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1200", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("200", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    //PreAuthorization
    @Test
    public void test_001_FuelMan_swipe_preAuthorizaiton_Completion() throws ApiException {
        fleetData.setOdometerReading("111");
        fleetData.setDriverId("11411");
        ProductData productData = new ProductData(ServiceLevel.FullServe, ProductCodeSet.IssuerSpecific);
        productData.add(ProductCode.Unleaded_Premium_Gas, UnitOfMeasure.Gallons, new BigDecimal(1), new BigDecimal(10), new BigDecimal(10));

        Transaction preRresponse = track.authorize(new BigDecimal(10), true)
                .withCurrency("USD")
                .withFleetData(fleetData)
                .execute();
        assertNotNull(preRresponse);

        // check message data
        PriorMessageInformation pmi = preRresponse.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1100", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("101", pmi.getFunctionCode());

        // check response
        assertEquals("000", preRresponse.getResponseCode());

        productData = new ProductData(ServiceLevel.FullServe, ProductCodeSet.IssuerSpecific);
//        productData.add("01", UnitOfMeasure.Liters, new BigDecimal(1), new BigDecimal(20), new BigDecimal(20));
//        productData.add("45", UnitOfMeasure.OtherOrUnknown, new BigDecimal(1), new BigDecimal(10), new BigDecimal(10));
//        productData.add("03", UnitOfMeasure.Liters, new BigDecimal(1), new BigDecimal(10), new BigDecimal(10));
//        productData.add("45", UnitOfMeasure.OtherOrUnknown, new BigDecimal(1), new BigDecimal(10), new BigDecimal(10));
        productData.add("02", UnitOfMeasure.Liters, new BigDecimal(1), new BigDecimal(10), new BigDecimal(10));

        Transaction response = preRresponse.preAuthCompletion(new BigDecimal(10))
                .withCurrency("USD")
                .withProductData(productData)
                .withFleetData(fleetData)
                .execute();
        assertNotNull(response);

        // check message data
        pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1220", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("202", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    //auth completion
    @Test
    public void test_021_FuelMan_swipe_AuthCapture_cards() throws ApiException {

        fleetData.setOdometerReading("111");
        fleetData.setDriverId("11411");

        Transaction preRresponse = track.authorize(new BigDecimal(30))
                .withCurrency("USD")
                .withFleetData(fleetData)
                .execute("ICR");
        assertNotNull(preRresponse);

        // check message data
        PriorMessageInformation pmi = preRresponse.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1100", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("100", pmi.getFunctionCode());

        // check response
        assertEquals("000", preRresponse.getResponseCode());

        ProductData productData = new ProductData(ServiceLevel.FullServe, ProductCodeSet.IssuerSpecific);
        productData.add("01", UnitOfMeasure.Liters, new BigDecimal(1), new BigDecimal(20), new BigDecimal(20));
        productData.add("02", UnitOfMeasure.OtherOrUnknown, new BigDecimal(1), new BigDecimal(30), new BigDecimal(30));

        Transaction response = preRresponse.capture(new BigDecimal(30))
                .withCurrency("USD")
                .withProductData(productData)
                .withFleetData(fleetData)
                .execute("ICR");
        assertNotNull(response);

        // check message data
        pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1220", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("201", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

//    ----------------Voyager fleet EMV---------------------

    @Test
    public void test_027_Voyager_Fleet_Emv() throws ApiException {
        CreditTrackData rvalue = new CreditTrackData();
        rvalue.setValue("7088850950270000149=32010100010100600");

        FleetData fleetData = new FleetData();
        fleetData.setOdometerReading("9876");
        fleetData.setDriverId("1234");

        ProductData productData = new ProductData(ServiceLevel.FullServe, ProductCodeSet.IssuerSpecific);
        productData.add("05", UnitOfMeasure.Gallons, new BigDecimal("10.720"), new BigDecimal("3.4664"), new BigDecimal("37.15"));

        Transaction response = rvalue.charge(new BigDecimal("37.15"))
                .withCurrency("USD")
                .withProductData(productData)
                .withFleetData(fleetData)
                .withTagData("4F0AA0000000049999C0001682023900840AA0000000049999C000168A025A33950500800080009A032021039B02E8009C01005F24032212315F280208405F2A0208405F3401029F02060000000001009F03060000000000009F0607A00000076810109F07023D009F080201539F090200019F0D05BC308088009F1A0208409F0E0500400000009F0F05BCB08098009F10200FA502A830B9000000000000000000000F0102000000000000000000000000009F2103E800259F2608DD53340458AD69B59F2701809F34031E03009F3501169F3303E0F8C89F360200019F37045876B0989F3901009F4005F000F0A0019F4104000000009F6E1308400003030001012059876123400987612340")
                .execute();
        assertNotNull(response);
        assertEquals(response.getResponseMessage(), "000", response.getResponseCode());
    }

    @Test
    public void test_027_Voyager_Fleet_Emv_9F6E() throws ApiException {
        CreditTrackData rvalue = new CreditTrackData();
        rvalue.setValue("7088850950270000149=32010100010100600");

        FleetData fleetData = new FleetData();
        fleetData.setOdometerReading("9876");
        fleetData.setDriverId("1234");

        ProductData productData = new ProductData(ServiceLevel.SelfServe, ProductCodeSet.IssuerSpecific);
        productData.add("09", UnitOfMeasure.Gallons, new BigDecimal("10.720"), new BigDecimal("3.4664"), new BigDecimal("37.15"));

        Transaction response = rvalue.charge(new BigDecimal("37.15"))
                .withCurrency("USD")
                .withProductData(productData)
                .withFleetData(fleetData)
                .withTagData("4F0AA0000000049999C0001682023900840AA0000000049999C000168A025A33950500800080009A032021039B02E8009C01005F24032212315F280208405F2A0208405F3401029F02060000000001009F03060000000000009F0607A00000076810109F07023D009F080201539F090200019F0D05BC308088009F1A0208409F0E0500400000009F0F05BCB08098009F10200FA502A830B9000000000000000000000F0102000000000000000000000000009F2103E800259F2608DD53340458AD69B59F2701809F34031E03009F3501169F3303E0F8C89F360200019F37045876B0989F3901009F4005F000F0A0019F4104000000009F6E1308400003030001012059876123400987612340")
                .execute();
        assertNotNull(response);
        assertEquals(response.getResponseMessage(), "000", response.getResponseCode());
    }


    @Test
    public void test_003_swipe_Voyager_refund_EMV() throws ApiException {
        CreditTrackData rvalue = new CreditTrackData();
        rvalue.setValue("7088850950270000149=32010100010100600");

        ProductData productData = new ProductData(ServiceLevel.FullServe, ProductCodeSet.IssuerSpecific);
        productData.add("01", UnitOfMeasure.Gallons, new BigDecimal("10.720"), new BigDecimal("3.4664"), new BigDecimal("37.15"));

        Transaction response = rvalue.refund(new BigDecimal("31.75"))
                .withCurrency("USD")
                .withFleetData(fleetData)
                .withProductData(productData)
                .withTagData("4F0AA0000000049999C0001682023900840AA0000000049999C000168A025A33950500800080009A032021039B02E8009C01005F24032212315F280208405F2A0208405F3401029F02060000000001009F03060000000000009F0607A00000076810109F07023D009F080201539F090200019F0D05BC308088009F1A0208409F0E0500400000009F0F05BCB08098009F10200FA502A830B9000000000000000000000F0102000000000000000000000000009F2103E800259F2608DD53340458AD69B59F2701809F34031E03009F3501169F3303E0F8C89F360200019F37045876B0989F3901009F4005F000F0A0019F4104000000009F6E1308400003030001012059876123400987612340")
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1220", pmi.getMessageTransactionIndicator());
        assertEquals("200009", pmi.getProcessingCode());
        assertEquals("200", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());

    }

    @Test
    public void test_swipe_Voyager_Auth_Capture_EMV() throws ApiException {
        CreditTrackData rvalue = new CreditTrackData();
        rvalue.setValue("7088850950270000149=32010100010100600");

        fleetData.setOdometerReading("111");
        fleetData.setDriverId("11411");

        Transaction preRresponse = rvalue.authorize(new BigDecimal(30))
                .withCurrency("USD")
                .withFleetData(fleetData)
                .withTagData("4F0AA0000000049999C0001682023900840AA0000000049999C000168A025A33950500800080009A032021039B02E8009C01005F24032212315F280208405F2A0208405F3401029F02060000000001009F03060000000000009F0607A00000076810109F07023D009F080201539F090200019F0D05BC308088009F1A0208409F0E0500400000009F0F05BCB08098009F10200FA502A830B9000000000000000000000F0102000000000000000000000000009F2103E800259F2608DD53340458AD69B59F2701809F34031E03009F3501169F3303E0F8C89F360200019F37045876B0989F3901009F4005F000F0A0019F4104000000009F6E1308400003030001012059876123400987612340")
                .execute();
        assertNotNull(preRresponse);

        // check message data
        PriorMessageInformation pmi = preRresponse.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1100", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("100", pmi.getFunctionCode());

        // check response
        assertEquals("000", preRresponse.getResponseCode());
        ProductData productData = new ProductData(ServiceLevel.FullServe, ProductCodeSet.IssuerSpecific);
        productData.add("05", UnitOfMeasure.Liters, new BigDecimal("1"), new BigDecimal("30"), new BigDecimal("30"));

        NtsData ntsData = new NtsData();
        preRresponse.setNtsData(ntsData);
        Transaction response = preRresponse.capture(new BigDecimal("30"))
                .withCurrency("USD")
                .withProductData(productData)
                .withFleetData(fleetData)
                .withTagData("4F0AA0000000049999C0001682023900840AA0000000049999C000168A025A33950500800080009A032021039B02E8009C01005F24032212315F280208405F2A0208405F3401029F02060000000001009F03060000000000009F0607A00000076810109F07023D009F080201539F090200019F0D05BC308088009F1A0208409F0E0500400000009F0F05BCB08098009F10200FA502A830B9000000000000000000000F0102000000000000000000000000009F2103E800259F2608DD53340458AD69B59F2701809F34031E03009F3501169F3303E0F8C89F360200019F37045876B0989F3901009F4005F000F0A0019F4104000000009F6E1308400003030001012059876123400987612340")
                .execute();
        assertNotNull(response);

        // check message data
        pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1220", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("201", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    @Test
    public void test_proximity_entry_method_code_coverage() throws ApiException {

        fleetData.setOdometerReading("111");
        fleetData.setDriverId("11411");

        track.setEntryMethod(EntryMethod.Proximity);

        Transaction preRresponse = track.authorize(new BigDecimal(30))
                .withCurrency("USD")
                .withFleetData(fleetData)
                .execute("ICR");
        assertNotNull(preRresponse);

        // check message data
        PriorMessageInformation pmi = preRresponse.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1100", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("100", pmi.getFunctionCode());

    }

    @Test
    public void test_shipping_address_dataCollect_code_coverage_only() throws ApiException {

        Address address = new Address();
        address.setName("My STORE");
        address.setStreetAddress1("1 MY STREET");
        address.setCity("MYTOWN");
        address.setPostalCode("90210");
        address.setState("KY");
        address.setCountry("USA");
        address.setType(AddressType.Billing);

        acceptorConfig.setAddress(address);
        config.setAcceptorConfig(acceptorConfig);

        Transaction response = track.charge(new BigDecimal(10))
                .withCurrency("USD")
                .withFleetData(fleetData)
                .execute();
        assertNotNull(response);

        assertEquals("000", response.getResponseCode());
    }

    @Test
    public void test_currencyCode_code_coverage() throws ApiException {
        track.setEntryMethod(EntryMethod.Proximity);
        Transaction response = track.authorize(new BigDecimal(1))
                .withCurrency("CAD")
                .withFee(FeeType.Surcharge, new BigDecimal(11))
                .withFleetData(fleetData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1100", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("101", pmi.getFunctionCode());

        assertEquals("000", response.getResponseCode());
    }

    @Test
    public void test_dataCollect_resubmit() throws ApiException {

        fleetData.setOdometerReading("111");
        fleetData.setDriverId("11411");

        Transaction preRresponse = track.authorize(new BigDecimal(30))
                .withCurrency("USD")
                .withFleetData(fleetData)
                .execute("ICR");
        assertNotNull(preRresponse);

        // check message data
        PriorMessageInformation pmi = preRresponse.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1100", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("100", pmi.getFunctionCode());

        // check response
        assertEquals("000", preRresponse.getResponseCode());

        ProductData productData = new ProductData(ServiceLevel.FullServe, ProductCodeSet.IssuerSpecific);
        productData.add("05", UnitOfMeasure.Liters, new BigDecimal(1), new BigDecimal(20), new BigDecimal(20));
        productData.add("45", UnitOfMeasure.OtherOrUnknown, new BigDecimal(1), new BigDecimal(10), new BigDecimal(10));

        Transaction response = preRresponse.capture(new BigDecimal(30))
                .withCurrency("USD")
                .withProductData(productData)
                .withFleetData(fleetData)
                .execute("ICR");
        assertNotNull(response);

        // check message data
        pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1220", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("201", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());

        Transaction resubmitResp = NetworkService.resubmitDataCollect(response.getTransactionToken())
                .withForceToHost(true)
                .execute();

        assertNotNull(resubmitResp);
        assertEquals(resubmitResp.getResponseCode(), "000");
    }

    @Test
    public void test_voyager_sale_1Fuel_5NonFuel() throws ApiException {
        fleetData.setOdometerReading("111");
        fleetData.setDriverId("11411");
        ProductData productData = new ProductData(ServiceLevel.FullServe, ProductCodeSet.IssuerSpecific);
        productData.addFuel("04", UnitOfMeasure.Gallons, new BigDecimal("1.23"), new BigDecimal("10"), new BigDecimal("10"));
        productData.addNonFuel(ProductCode.Tires, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("12"), new BigDecimal("30"));
        productData.addNonFuel(ProductCode.Oil_Change, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("14"), new BigDecimal("50"));
        productData.addNonFuel(ProductCode.Batteries, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("13"), new BigDecimal("40"));
        productData.addNonFuel(ProductCode.Wipers, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("15"), new BigDecimal("60"));
        productData.addNonFuel(ProductCode.Brake_Service, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("11"), new BigDecimal("20"));

        Transaction response = track.charge(new BigDecimal("10"))
                .withCurrency("USD")
                .withProductData(productData)
                .withFleetData(fleetData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1200", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("200", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    @Test
    public void test_voyager_sale_1Fuel_4NonFuel() throws ApiException {
        fleetData.setOdometerReading("111");
        fleetData.setDriverId("11411");
        ProductData productData = new ProductData(ServiceLevel.FullServe, ProductCodeSet.IssuerSpecific);
        productData.addFuel("04", UnitOfMeasure.Gallons, new BigDecimal("1"), new BigDecimal("10"), new BigDecimal("10"));
        productData.addNonFuel(ProductCode.Tires, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("12"), new BigDecimal("30"));
        productData.addNonFuel(ProductCode.Oil_Change, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("14"), new BigDecimal("50"));
        productData.addNonFuel(ProductCode.Batteries, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("13"), new BigDecimal("40"));
        productData.addNonFuel(ProductCode.Wipers, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("13"), new BigDecimal("60"));

        Transaction response = track.charge(new BigDecimal("10"))
                .withCurrency("USD")
                .withProductData(productData)
                .withFleetData(fleetData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1200", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("200", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    @Test
    public void test_voyager_sale_1Fuel_3NonFuel() throws ApiException {
        fleetData.setOdometerReading("112");
        fleetData.setDriverId("11711");
        ProductData productData = new ProductData(ServiceLevel.FullServe, ProductCodeSet.IssuerSpecific);
        productData.addFuel("04", UnitOfMeasure.Gallons, new BigDecimal("1"), new BigDecimal("10"), new BigDecimal("11"));
        productData.addNonFuel(ProductCode.Car_Wash, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("12"), new BigDecimal("10"));
        productData.addNonFuel(ProductCode.Brake_Service, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("16"), new BigDecimal("10"));
        productData.addNonFuel(ProductCode.Tires, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("19"), new BigDecimal("10"));

        Transaction response = track.charge(new BigDecimal("10"))
                .withCurrency("USD")
                .withProductData(productData)
                .withFleetData(fleetData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1200", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("200", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    @Test
    public void test_voyager_sale_1Fuel_2NonFuel() throws ApiException {
        fleetData.setOdometerReading("111");
        fleetData.setDriverId("11411");
        ProductData productData = new ProductData(ServiceLevel.FullServe, ProductCodeSet.IssuerSpecific);
        productData.addFuel("04", UnitOfMeasure.Gallons, new BigDecimal("1"), new BigDecimal("10"), new BigDecimal("10"));
        productData.addNonFuel(ProductCode.Car_Wash, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("10"), new BigDecimal("10"));
        productData.addNonFuel(ProductCode.Brake_Service, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("11"), new BigDecimal("10"));

        Transaction response = track.charge(new BigDecimal("10"))
                .withCurrency("USD")
                .withProductData(productData)
                .withFleetData(fleetData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1200", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("200", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    @Test
    public void test_voyager_sale_1Fuel_1NonFuel() throws ApiException {
        fleetData.setOdometerReading("111");
        fleetData.setDriverId("11411");
        ProductData productData = new ProductData(ServiceLevel.FullServe, ProductCodeSet.IssuerSpecific);
        productData.addFuel("04", UnitOfMeasure.Gallons, new BigDecimal("1"), new BigDecimal("10"), new BigDecimal("10"));
        productData.addNonFuel(ProductCode.Car_Wash, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("10"), new BigDecimal("10"));

        Transaction response = track.charge(new BigDecimal("10"))
                .withCurrency("USD")
                .withProductData(productData)
                .withFleetData(fleetData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1200", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("200", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    @Test
    public void test_voyager_sale_Fuel_7NonFuel_combining() throws ApiException {
        fleetData.setOdometerReading("111");
        fleetData.setDriverId("11411");
        ProductData productData = new ProductData(ServiceLevel.FullServe, ProductCodeSet.IssuerSpecific);
        productData.addFuel("04", UnitOfMeasure.Gallons, new BigDecimal("1"), new BigDecimal("10"), new BigDecimal("10"));
        productData.addNonFuel(ProductCode.Tires, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("12"), new BigDecimal("30"));
        productData.addNonFuel(ProductCode.Oil_Change, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("14"), new BigDecimal("50"));
        productData.addNonFuel(ProductCode.Batteries, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("13"), new BigDecimal("40"));
        productData.addNonFuel(ProductCode.Wipers, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("15"), new BigDecimal("60"));
        productData.addNonFuel(ProductCode.Brake_Service, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("11"), new BigDecimal("20"));
        productData.addNonFuel(ProductCode.Car_Wash, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("10"), new BigDecimal("10"));
        productData.addNonFuel(ProductCode.Groceries, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("10"), new BigDecimal("10"));

        Transaction response = track.charge(new BigDecimal("10"))
                .withCurrency("USD")
                .withProductData(productData)
                .withFleetData(fleetData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1200", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("200", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    @Test
    public void test_voyager_sale_onlyFuel() throws ApiException {
        fleetData.setOdometerReading("111");
        fleetData.setDriverId("11411");
        ProductData productData = new ProductData(ServiceLevel.FullServe, ProductCodeSet.IssuerSpecific);
        productData.addFuel("04", UnitOfMeasure.Gallons, new BigDecimal("1"), new BigDecimal("10"), new BigDecimal("10"));

        Transaction response = track.charge(new BigDecimal("10"))
                .withCurrency("USD")
                .withProductData(productData)
                .withFleetData(fleetData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1200", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("200", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    @Test
    public void test_voyager_authorize_product_1F5NF() throws ApiException {
        ProductData productData = new ProductData(ServiceLevel.FullServe, ProductCodeSet.IssuerSpecific);
        productData.addFuel("04", UnitOfMeasure.Gallons, new BigDecimal("1"), new BigDecimal("10"), new BigDecimal("10"));
        productData.addNonFuel(ProductCode.Tires, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("12"), new BigDecimal("30"));
        productData.addNonFuel(ProductCode.Oil_Change, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("14"), new BigDecimal("50"));
        productData.addNonFuel(ProductCode.Batteries, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("13"), new BigDecimal("40"));
        productData.addNonFuel(ProductCode.Wipers, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("15"), new BigDecimal("60"));
        productData.addNonFuel(ProductCode.Brake_Service, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("11"), new BigDecimal("20"));
        productData.addNonFuel(ProductCode.Car_Wash, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("11"), new BigDecimal("20"));

        Transaction response = track.authorize(new BigDecimal("10"), true)
                .withCurrency("USD")
                .withProductData(productData)
                .withFleetData(fleetData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1100", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("101", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    @Test
    public void test_voyager_capture() throws ApiException {
        Transaction transaction = Transaction.fromNetwork(
                new BigDecimal(10),
                "TYPE04",
                new NtsData(FallbackCode.None, AuthorizerCode.Interchange_Authorized),
                track
        );

        ProductData productData = new ProductData(ServiceLevel.FullServe, ProductCodeSet.IssuerSpecific);
        productData.addFuel("04", UnitOfMeasure.Gallons, new BigDecimal("1"), new BigDecimal("10"), new BigDecimal("10"));
        productData.addNonFuel(ProductCode.Tires, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("12"), new BigDecimal("30"));
        productData.addNonFuel(ProductCode.Oil_Change, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("14"), new BigDecimal("50"));
        productData.addNonFuel(ProductCode.Batteries, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("13"), new BigDecimal("40"));
        productData.addNonFuel(ProductCode.Wipers, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("15"), new BigDecimal("60"));
        Transaction response = transaction.capture(new BigDecimal("10"))
                .withCurrency("USD")
                .withProductData(productData)
                .withFleetData(fleetData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1220", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("201", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    @Test
    public void test_voyager_void() throws ApiException {
        ProductData productData = new ProductData(ServiceLevel.FullServe, ProductCodeSet.IssuerSpecific);
        productData.addFuel("04", UnitOfMeasure.Gallons, new BigDecimal("1"), new BigDecimal("10"), new BigDecimal("10"));
        productData.addNonFuel(ProductCode.Tires, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("12"), new BigDecimal("30"));
        productData.addNonFuel(ProductCode.Oil_Change, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("14"), new BigDecimal("50"));
        productData.addNonFuel(ProductCode.Batteries, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("13"), new BigDecimal("40"));
        productData.addNonFuel(ProductCode.Wipers, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("15"), new BigDecimal("60"));

        Transaction sale = track.charge(new BigDecimal("12"))
                .withCurrency("USD")
                .withProductData(productData)
                .withFleetData(fleetData)
                .execute();
        assertNotNull(sale);
        assertEquals("000", sale.getResponseCode());

        Transaction response = sale.voidTransaction()
                .withReferenceNumber("976660")
                .withProductData(productData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1420", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("441", pmi.getFunctionCode());
        assertEquals("4351", pmi.getMessageReasonCode());

        // check response
        assertEquals("400", response.getResponseCode());
    }

    @Test
    public void test_swipe_sale_voyager_odometerAndDriverId() throws ApiException {
        FleetData fleetData = new FleetData();
        fleetData.setOdometerReading("111");
        fleetData.setDriverId("11411");
        ProductData productData = new ProductData(ServiceLevel.FullServe, ProductCodeSet.IssuerSpecific);
        productData.add("04", UnitOfMeasure.Gallons, new BigDecimal(1), new BigDecimal(10), new BigDecimal(10));

        Transaction response = track.charge(new BigDecimal(10))
                .withCurrency("USD")
                .withProductData(productData)
                .withFleetData(fleetData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1200", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("200", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    @Test
    public void test_swipe_sale_voyager_odometerAndVehicleNo() throws ApiException {
        FleetData fleetData = new FleetData();
        fleetData.setOdometerReading("111");
        fleetData.setVehicleNumber("DF35671");
        ProductData productData = new ProductData(ServiceLevel.FullServe, ProductCodeSet.IssuerSpecific);
        productData.add("04", UnitOfMeasure.Gallons, new BigDecimal(1), new BigDecimal(10), new BigDecimal(10));

        Transaction response = track.charge(new BigDecimal(10))
                .withCurrency("USD")
                .withProductData(productData)
                .withFleetData(fleetData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1200", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("200", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    @Test
    public void test_swipe_sale_voyager_odometerAndIDNo() throws ApiException {
        FleetData fleetData = new FleetData();
        fleetData.setOdometerReading("111");
        fleetData.setIdNumber("35671");
        ProductData productData = new ProductData(ServiceLevel.FullServe, ProductCodeSet.IssuerSpecific);
        productData.add("04", UnitOfMeasure.Gallons, new BigDecimal(1), new BigDecimal(10), new BigDecimal(10));

        Transaction response = track.charge(new BigDecimal(10))
                .withCurrency("USD")
                .withProductData(productData)
                .withFleetData(fleetData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1200", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("200", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    @Test
    public void test_swipe_sale_voyager_UnitOfMeasure_KW() throws ApiException {
        track = TestCards.VoyagerSwipe();
        FleetData fleetData = new FleetData();
        fleetData.setOdometerReading("111");
        fleetData.setIdNumber("35671");
        ProductData productData = new ProductData(ServiceLevel.FullServe, ProductCodeSet.IssuerSpecific);
        productData.add("04", UnitOfMeasure.Kilowatt_Hour, new BigDecimal("1.2"), new BigDecimal("10.44"), new BigDecimal("10.33"));

        Transaction response = track.charge(new BigDecimal("10"))
                .withCurrency("USD")
                .withProductData(productData)
                .withFleetData(fleetData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1200", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("200", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    @Test
    public void test_swipe_sale_voyager_UnitOfMeasure_Hours() throws ApiException {
        track = TestCards.VoyagerSwipe();
        FleetData fleetData = new FleetData();
        fleetData.setOdometerReading("111");
        fleetData.setIdNumber("35671");
        ProductData productData = new ProductData(ServiceLevel.FullServe, ProductCodeSet.IssuerSpecific);
        productData.add("04", UnitOfMeasure.Hours, new BigDecimal("1.23"), new BigDecimal("10"), new BigDecimal("10"));

        Transaction response = track.charge(new BigDecimal("10"))
                .withCurrency("USD")
                .withProductData(productData)
                .withFleetData(fleetData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1200", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("200", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    @Test
    public void test_swipe_sale_voyager_UnitOfMeasure_Minutes() throws ApiException {
        track = TestCards.VoyagerSwipe();
        FleetData fleetData = new FleetData();
        fleetData.setOdometerReading("111");
        fleetData.setIdNumber("35671");
        ProductData productData = new ProductData(ServiceLevel.FullServe, ProductCodeSet.IssuerSpecific);
        productData.add("04", UnitOfMeasure.Minutes, new BigDecimal("1"), new BigDecimal("10"), new BigDecimal("10"));

        Transaction response = track.charge(new BigDecimal("10"))
                .withCurrency("USD")
                .withProductData(productData)
                .withFleetData(fleetData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1200", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("200", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    @Test
    public void test_codeCoverage_ICR_authorization() throws ApiException {
        track = TestCards.MasterCardFleetSwipe();
        Transaction response = track.authorize(new BigDecimal(1), true)
                .withCurrency("USD")
                .withFleetData(fleetData)
                .execute("ICR");
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1100", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("101", pmi.getFunctionCode());

        // check response
//        assertEquals(response.getResponseMessage(), "000", response.getResponseCode());

        // partial approval cancellation
        Transaction reversal = response.cancel()
//                .withReferenceNumber(response.getReferenceNumber())
                .execute();
        assertNotNull(reversal);

        pmi = reversal.getMessageInformation();
        assertEquals("1420", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("441", pmi.getFunctionCode());
        assertEquals("4352", pmi.getMessageReasonCode());

        assertEquals(reversal.getResponseMessage(), "400", reversal.getResponseCode());

    }

    @Test
    public void test_codeCoverage_void_referenceNumber() throws ApiException {
        card = TestCards.VisaFleetManual(true, true);
        track = TestCards.VisaFleetSwipe();
        ProductData productData = new ProductData(ServiceLevel.FullServe, ProductCodeSet.Conexxus_3_Digit);
        productData.add("014", UnitOfMeasure.Gallons, new BigDecimal(1), new BigDecimal(10), new BigDecimal(10));

        Transaction response = track.charge(new BigDecimal("40"))
                .withCurrency("USD")
                .withProductData(productData)
                .withFleetData(fleetData)
                .execute();
        assertNotNull(response);
//        assertEquals("002", response.getResponseCode());
        assertNotNull(response.getAuthorizedAmount());

        BigDecimal authorizedAmount = response.getAuthorizedAmount();
//        assertNotEquals(new BigDecimal("40"), authorizedAmount);

        Transaction voidResponse = response.voidTransaction(authorizedAmount)
                .withCurrency("USD")
//                .withReferenceNumber(response.getReferenceNumber())
                .withCustomerInitiated(true)
                .withPartialApproval(true)
                .execute();
        assertNotNull(voidResponse);

        PriorMessageInformation pmi = voidResponse.getMessageInformation();
        assertNotNull(pmi);
        // check message data
        assertEquals("1420", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("441", pmi.getFunctionCode());
        assertEquals("4353", pmi.getMessageReasonCode());

        // check response
        assertEquals("400", voidResponse.getResponseCode());
    }

    @Test
    public void test_swipe_sale_DE22_cardCapture_CodeCoverage() throws ApiException {
        acceptorConfig.setCardCaptureCapability(false);

        FleetData fleetData = new FleetData();
        fleetData.setOdometerReading("111");
        fleetData.setIdNumber("35671");

        ProductData productData = new ProductData(ServiceLevel.FullServe, ProductCodeSet.IssuerSpecific);
        productData.add("04", UnitOfMeasure.Minutes, new BigDecimal("1"), new BigDecimal("10"), new BigDecimal("10"));

        Transaction response = track.charge(new BigDecimal("10"))
                .withCurrency("USD")
                .withProductData(productData)
                .withFleetData(fleetData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1200", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("200", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }


    @Test
    public void test_012_swipe_sale_voyager_product_10321() throws ApiException {
        fleetData.setOdometerReading("111");
        fleetData.setDriverId("11411");
        fleetData.setVehicleNumber("5365");
        fleetData.setIdNumber("1298");
        ProductData productData = new ProductData(ServiceLevel.FullServe, ProductCodeSet.IssuerSpecific);
        productData.add("04", UnitOfMeasure.Gallons, new BigDecimal(1), new BigDecimal(10), new BigDecimal(10));

        Transaction response = track.charge(new BigDecimal(10))
                .withCurrency("USD")
                .withProductData(productData)
                .withFleetData(fleetData)
                .withTagData("4F07A0000007681010820239008407A00000076810108A025A33950500800080009A032021039B02E8009C01005F280208405F2A0208405F3401029F02060000000001009F03060000000000009F0607A00000076810109F07023D009F080201539F090200019F0D05BC308088009F1A0208409F0E0500400000009F0F05BCB08098009F10200FA502A830B9000000000000000000000F0102000000000000000000000000009F2103E800259F2608DD53340458AD69B59F2701809F34031E03009F3501169F3303E0F8C89F360200019F37045876B0989F3901009F4005F000F0A0019F4104000000009F0A06000210840000")
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1200", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("200", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    //  AddFuel() & AddNonFuel()
    @Test
    public void test_001_manual_sale_Fuel_nonFuel() throws ApiException {
        ProductData productData = new ProductData(ServiceLevel.SelfServe, ProductCodeSet.GlobalPayments, ProductDataFormat.GlobalPaymentsStandardFormat);
        productData.addFuel(ProductCode.UNLEADED_PLUS_ETHANOL, UnitOfMeasure.Liters, new BigDecimal("5.12"), new BigDecimal("50.00"), new BigDecimal("111.2"));
        productData.addNonFuel(ProductCode.Filters, UnitOfMeasure.Units, new BigDecimal("5.12"), new BigDecimal("50.00"), new BigDecimal("111.2"));
        productData.addNonFuel(ProductCode.Restaurant, UnitOfMeasure.OtherOrUnknown, new BigDecimal("5.12"), new BigDecimal("50.00"), new BigDecimal("111.2"));
        productData.addNonFuel(ProductCode.Natural_Gas, UnitOfMeasure.Quarts, new BigDecimal("5.12"), new BigDecimal("50.00"), new BigDecimal("111.2"));

        Transaction response = card.charge(new BigDecimal("111.2"))
                .withCurrency("USD")
                .withFleetData(fleetData)
                .withProductData(productData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1200", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("200", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    @Test
    public void test_002_track_sale_Fuel_nonFuel() throws ApiException {
        ProductData productData = new ProductData(ServiceLevel.SelfServe, ProductCodeSet.GlobalPayments, ProductDataFormat.GlobalPaymentsStandardFormat);
        productData.addFuel(ProductCode.Unleaded_Premium_Gas, UnitOfMeasure.ImperialGallons, new BigDecimal("11.12"), new BigDecimal("10.00"), new BigDecimal("111.2"));
        productData.addNonFuel(ProductCode.UNLEADED_PLUS_ETHANOL, UnitOfMeasure.Liters, new BigDecimal("5.12"), new BigDecimal("50.00"), new BigDecimal("111.2"));
        productData.addNonFuel(ProductCode.Restaurant, UnitOfMeasure.OtherOrUnknown, new BigDecimal("5.12"), new BigDecimal("50.00"), new BigDecimal("111.2"));

        Transaction response = track.charge(new BigDecimal("111.2"))
                .withCurrency("USD")
                .withFleetData(fleetData)
                .withProductData(productData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1200", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("200", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    @Test
    public void test_003_sale_nonFuel_Only() throws ApiException {
        ProductData productData = new ProductData(ServiceLevel.SelfServe, ProductCodeSet.GlobalPayments, ProductDataFormat.GlobalPaymentsStandardFormat);
        productData.addNonFuel(ProductCode.UNLEADED_PLUS_ETHANOL, UnitOfMeasure.Liters, new BigDecimal("5.12"), new BigDecimal("50.00"), new BigDecimal("111.2"));
        productData.addNonFuel(ProductCode.Restaurant, UnitOfMeasure.OtherOrUnknown, new BigDecimal("5.12"), new BigDecimal("50.00"), new BigDecimal("111.2"));
        productData.addNonFuel(ProductCode.Natural_Gas, UnitOfMeasure.Quarts, new BigDecimal("5.12"), new BigDecimal("50.00"), new BigDecimal("111.2"));

        Transaction response = track.charge(new BigDecimal("111.2"))
                .withCurrency("USD")
                .withFleetData(fleetData)
                .withProductData(productData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1200", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("200", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    @Test
    public void test_004_sale_Fuel_only() throws ApiException {
        ProductData productData = new ProductData(ServiceLevel.SelfServe, ProductCodeSet.GlobalPayments, ProductDataFormat.GlobalPaymentsStandardFormat);
        productData.addFuel(ProductCode.Regular_Leaded, UnitOfMeasure.Gallons, new BigDecimal("11.12"), new BigDecimal("10.00"), new BigDecimal("111.2"));
        productData.addFuel(ProductCode.UNLEADED_PLUS_ETHANOL, UnitOfMeasure.Liters, new BigDecimal("5.12"), new BigDecimal("50.00"), new BigDecimal("111.2"));
        productData.addFuel(ProductCode.Restaurant, UnitOfMeasure.OtherOrUnknown, new BigDecimal("5.12"), new BigDecimal("50.00"), new BigDecimal("111.2"));
        productData.addFuel(ProductCode.SUPER_UNLEADED_ETHANOL, UnitOfMeasure.ImperialGallons, new BigDecimal("5.12"), new BigDecimal("50.00"), new BigDecimal("111.2"));
        productData.addFuel(ProductCode.Unleaded_Premium_Gas, UnitOfMeasure.Liters, new BigDecimal("5.12"), new BigDecimal("50.00"), new BigDecimal("111.2"));

        Transaction response = track.charge(new BigDecimal("111.2"))
                .withCurrency("USD")
                .withFleetData(fleetData)
                .withProductData(productData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1200", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("200", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

//    Add product with same product code using addFuel/addNonFuel method
@Test
public void test_sale_same_Fuel_products() throws ApiException {
    ProductData productData = new ProductData(ServiceLevel.SelfServe, ProductCodeSet.GlobalPayments, ProductDataFormat.GlobalPaymentsStandardFormat);
    productData.addFuel(ProductCode.Regular_Leaded, UnitOfMeasure.Gallons, new BigDecimal("11.12"), new BigDecimal("10.00"), new BigDecimal("111.2"));
    productData.addFuel(ProductCode.Regular_Leaded, UnitOfMeasure.Liters, new BigDecimal("5.12"), new BigDecimal("50.00"), new BigDecimal("111.2"));

        Transaction response = track.charge(new BigDecimal("111.2"))
                .withCurrency("USD")
                .withFleetData(fleetData)
                .withProductData(productData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1200", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("200", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    @Test
    public void test_001_manual_authorization_completion_same_Products() throws ApiException {
        card = TestCards.VisaFleetManual(true, true);
        track = TestCards.VisaFleetSwipe();
        fleetData.setOdometerReading("111");
        fleetData.setDriverId("11411");

        Transaction preRresponse = track.authorize(new BigDecimal(10), true)
                .withCurrency("USD")
                .withFleetData(fleetData)
                .withFee(FeeType.TransactionFee, new BigDecimal(1))
                .execute();
        assertNotNull(preRresponse);

        // check message data
        PriorMessageInformation pmi = preRresponse.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1100", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("101", pmi.getFunctionCode());

        // check response
        assertEquals("000", preRresponse.getResponseCode());

        ProductData productData = new ProductData(ServiceLevel.SelfServe, ProductCodeSet.GlobalPayments, ProductDataFormat.GlobalPaymentsStandardFormat);
        productData.addFuel(ProductCode.Unleaded_Premium_Gas, UnitOfMeasure.ImperialGallons, new BigDecimal("5.12"), new BigDecimal("10.00"), new BigDecimal("111.2"));
        productData.addFuel(ProductCode.Unleaded_Premium_Gas, UnitOfMeasure.ImperialGallons, new BigDecimal("5.10"), new BigDecimal("10.00"), new BigDecimal("111.2"));
        productData.addNonFuel(ProductCode.Lamps, UnitOfMeasure.Units, new BigDecimal("5.12"), new BigDecimal("50.00"), new BigDecimal("111.2"));
        productData.addNonFuel(ProductCode.Restaurant, UnitOfMeasure.OtherOrUnknown, new BigDecimal("5.00"), new BigDecimal("50.00"), new BigDecimal("250.0"));
        productData.addNonFuel(ProductCode.Restaurant, UnitOfMeasure.OtherOrUnknown, new BigDecimal("5.12"), new BigDecimal("50.00"), new BigDecimal("250.0"));
        productData.addNonFuel(ProductCode.Restaurant, UnitOfMeasure.OtherOrUnknown, new BigDecimal("5.12"), new BigDecimal("50.00"), new BigDecimal("250.0"));

        Transaction response = preRresponse.preAuthCompletion(new BigDecimal(10))
                .withCurrency("USD")
                .withProductData(productData)
                .withFleetData(fleetData)
                .execute();
        assertNotNull(response);

        // check message data
        pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1220", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("201", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    @Test
    public void test_003_swipe_charge_same_products() throws ApiException {
        track = TestCards.MasterCardFleetSwipe();
        fleetData.setServicePrompt("00");
        productData.addNonFuel(ProductCode.Lamps, UnitOfMeasure.Units, new BigDecimal("5.12"), new BigDecimal("50.00"), new BigDecimal("111.2"));
        productData.addNonFuel(ProductCode.Lamps, UnitOfMeasure.Units, new BigDecimal("5.12"), new BigDecimal("50.00"), new BigDecimal("111.2"));
        productData.addNonFuel(ProductCode.Batteries, UnitOfMeasure.Quarts, new BigDecimal("20.00"), new BigDecimal("3.00"), new BigDecimal("250.0"));
        productData.addNonFuel(ProductCode.Batteries, UnitOfMeasure.Quarts, new BigDecimal("10.12"), new BigDecimal("50.00"), new BigDecimal("250.0"));
        productData.addNonFuel(ProductCode.Batteries, UnitOfMeasure.Quarts, new BigDecimal("5.12"), new BigDecimal("50.00"), new BigDecimal("250.0"));

        Transaction response = track.charge(new BigDecimal(10))
                .withCurrency("USD")
                .withFleetData(fleetData)
                .withProductData(productData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1200", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("200", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());

    }

    // more than 6 products for rollup
    @Test
    public void test_mcrollup_swipe_charge_products() throws ApiException {
        track = TestCards.MasterCardFleetSwipe();
        fleetData.setServicePrompt("00");
        productData.addFuel("04", UnitOfMeasure.Gallons, new BigDecimal("1"), new BigDecimal("10"), new BigDecimal("10"));
        productData.addNonFuel(ProductCode.Tires, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("12"), new BigDecimal("30"));
        productData.addNonFuel(ProductCode.Oil_Change, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("14"), new BigDecimal("50"));
        productData.addNonFuel(ProductCode.Batteries, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("13"), new BigDecimal("40"));
        productData.addNonFuel(ProductCode.Wipers, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("15"), new BigDecimal("60"));
        productData.addNonFuel(ProductCode.Brake_Service, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("11"), new BigDecimal("20"));
        productData.addNonFuel(ProductCode.Car_Wash, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("11"), new BigDecimal("20"));
        productData.addNonFuel(ProductCode.Filters, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("10"), new BigDecimal("15.50"));


        Transaction response = track.charge(new BigDecimal(10))
                .withCurrency("USD")
                .withFleetData(fleetData)
                .withProductData(productData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1200", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("200", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());

    }

    //No rollup for 6 products
    @Test
    public void test_mcrollup_swipe_charge_products2() throws ApiException {
        track = TestCards.MasterCardFleetSwipe();
        fleetData.setServicePrompt("00");
        productData.addFuel("04", UnitOfMeasure.Gallons, new BigDecimal("1"), new BigDecimal("10"), new BigDecimal("10"));
        productData.addNonFuel(ProductCode.Tires, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("12"), new BigDecimal("30"));
        productData.addNonFuel(ProductCode.Oil_Change, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("14"), new BigDecimal("50"));
        productData.addNonFuel(ProductCode.Batteries, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("13"), new BigDecimal("40"));
        productData.addNonFuel(ProductCode.Wipers, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("15"), new BigDecimal("60"));
        productData.addNonFuel(ProductCode.Brake_Service, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("11"), new BigDecimal("20"));


        Transaction response = track.charge(new BigDecimal(10))
                .withCurrency("USD")
                .withFleetData(fleetData)
                .withProductData(productData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1200", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("200", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());

    }

    //more than 2 fuel product
    @Test
    public void test_mcrollup_swipe_charge_products3() throws ApiException {
        track = TestCards.MasterCardFleetSwipe();
        fleetData.setServicePrompt("00");
        productData.addFuel("04", UnitOfMeasure.Gallons, new BigDecimal("1"), new BigDecimal("10"), new BigDecimal("10"));
        productData.addFuel(ProductCode.CNG_Gas, UnitOfMeasure.Kilograms, new BigDecimal("1"), new BigDecimal("10"), new BigDecimal("10"));
        productData.addNonFuel(ProductCode.Tires, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("12"), new BigDecimal("30"));
        productData.addNonFuel(ProductCode.Oil_Change, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("14"), new BigDecimal("50"));
        productData.addNonFuel(ProductCode.Batteries, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("13"), new BigDecimal("40"));
        productData.addNonFuel(ProductCode.Wipers, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("15"), new BigDecimal("60"));
        productData.addNonFuel(ProductCode.Brake_Service, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("11"), new BigDecimal("20"));

        UnsupportedOperationException exception = assertThrows(
                UnsupportedOperationException.class,
                () -> track.charge(new BigDecimal(10))
                        .withCurrency("USD")
                        .withFleetData(fleetData)
                        .withProductData(productData)
                        .execute()
        );

        assertEquals("Number of Fuel product should not more than 1", exception.getMessage());

    }

    @Test
    public void test_VisaFleet_Charge_ManualSale() throws ApiException {
        card = TestCards.VisaFleetManual(true, true);

        ProductData productData = new ProductData(ServiceLevel.SelfServe, ProductCodeSet.GlobalPayments,ProductDataFormat.GlobalPaymentsStandardFormat);
        productData.addFuel(ProductCode.Regular_Leaded, UnitOfMeasure.Gallons, new BigDecimal("11.12"), new BigDecimal("10.00"), new BigDecimal("111.2"));
        productData.addNonFuel(ProductCode.Batteries, UnitOfMeasure.Units, new BigDecimal("5.12"), new BigDecimal("5.00"), new BigDecimal("21.2"));

        Transaction response = card.charge(new BigDecimal("111.2"))
                .withCurrency("USD")
                .withFleetData(fleetData)
                .withProductData(productData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1200", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("200", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    @Test
    public void test_VisaFleet_Charge_SwipeWithMoreThan6Products_UsesMisc90Rollup() throws ApiException {
        track = TestCards.VisaFleetSwipe();

        fleetData.setServicePrompt("00");
        productData.addFuel("04", UnitOfMeasure.Gallons, new BigDecimal("1"), new BigDecimal("10"), new BigDecimal("5"));
        productData.addNonFuel("89", UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("10"), new BigDecimal("41")); //62
        productData.addNonFuel(ProductCode.Tires, UnitOfMeasure.Units, new BigDecimal("1"), new BigDecimal("12"), new BigDecimal("15"));
        productData.addNonFuel(ProductCode.Groceries, UnitOfMeasure.Liters, new BigDecimal("1"), new BigDecimal("14"), new BigDecimal("25"));
        productData.addNonFuel(ProductCode.Batteries, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("13"), new BigDecimal("20"));
        productData.addNonFuel(ProductCode.Wipers, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("15"), new BigDecimal("35"));
        productData.addNonFuel(ProductCode.Brake_Service, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("11"), new BigDecimal("30"));
        productData.addNonFuel(ProductCode.Groceries, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("11"), new BigDecimal("5"));
        productData.addNonFuel(ProductCode.Beer_and_Wine, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("11"), new BigDecimal("40"));
        productData.addNonFuel(ProductCode.Filters, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("11"), new BigDecimal("45"));

        Transaction response = track.charge(new BigDecimal(10))
                .withCurrency("USD")
                .withFleetData(fleetData)
                .withProductData(productData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1200", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("200", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    //Negative scenerio if more than 2 fuel product
    @Test
    public void test_VisaFleet_Charge_SwipeWithMultipleFuelProducts_ThrowsException() throws UnsupportedOperationException {
        track = TestCards.VisaFleetSwipe();
        fleetData.setServicePrompt("00");
        productData.addFuel("04", UnitOfMeasure.Gallons, new BigDecimal("1"), new BigDecimal("10"), new BigDecimal("10"));
        productData.addFuel(ProductCode.CNG_Gas, UnitOfMeasure.Kilograms, new BigDecimal("1"), new BigDecimal("10"), new BigDecimal("10"));
        productData.addNonFuel(ProductCode.Tires, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("12"), new BigDecimal("30"));
        productData.addNonFuel(ProductCode.Oil_Change, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("14"), new BigDecimal("50"));
        productData.addNonFuel(ProductCode.Batteries, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("13"), new BigDecimal("40"));

        UnsupportedOperationException exception = assertThrows(
                UnsupportedOperationException.class,
                () -> track.charge(new BigDecimal(10))
                        .withCurrency("USD")
                        .withFleetData(fleetData)
                        .withProductData(productData)
                        .execute()
        );

        assertEquals("Number of Fuel product should not more than 1", exception.getMessage());

    }

    @Test
    public void test_voyager_no_rollup_6products() throws ApiException {
        track = TestCards.VoyagerSwipe();
        fleetData.setServicePrompt("02");
        fleetData.setOdometerReading("111");
        fleetData.setDriverId("11411");
        productData.addFuel("04", UnitOfMeasure.Gallons, new BigDecimal("1"), new BigDecimal("10"), new BigDecimal("10"));
        productData.addNonFuel(ProductCode.Tires, UnitOfMeasure.OtherOrUnknown, new BigDecimal("2"), new BigDecimal("12"), new BigDecimal("24"));
        productData.addNonFuel(ProductCode.Oil_Change, UnitOfMeasure.OtherOrUnknown, new BigDecimal("2"), new BigDecimal("14"), new BigDecimal("28"));
        productData.addNonFuel(ProductCode.Batteries, UnitOfMeasure.OtherOrUnknown, new BigDecimal("2"), new BigDecimal("13"), new BigDecimal("26"));
        productData.addNonFuel(ProductCode.Wipers, UnitOfMeasure.OtherOrUnknown, new BigDecimal("2"), new BigDecimal("15"), new BigDecimal("30"));
        productData.addNonFuel(ProductCode.Brake_Service, UnitOfMeasure.OtherOrUnknown, new BigDecimal("2"), new BigDecimal("11"), new BigDecimal("22"));

        Transaction response = track.charge(new BigDecimal(140))
                .withCurrency("USD")
                .withFleetData(fleetData)
                .withProductData(productData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1200", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("200", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    // more than 6 products
    @Test
    public void test_voyager_rollup_6products() throws ApiException {
        track = TestCards.VoyagerSwipe();
        fleetData.setServicePrompt("02");
        fleetData.setOdometerReading("111");
        fleetData.setDriverId("11411");
        productData.addFuel("04", UnitOfMeasure.Gallons, new BigDecimal("1"), new BigDecimal("10"), new BigDecimal("10"));
        productData.addNonFuel(ProductCode.Tires, UnitOfMeasure.OtherOrUnknown, new BigDecimal("2"), new BigDecimal("12"), new BigDecimal("24"));
        productData.addNonFuel(ProductCode.Oil_Change, UnitOfMeasure.OtherOrUnknown, new BigDecimal("2"), new BigDecimal("14"), new BigDecimal("28"));
        productData.addNonFuel(ProductCode.Batteries, UnitOfMeasure.OtherOrUnknown, new BigDecimal("2"), new BigDecimal("13"), new BigDecimal("26"));
        productData.addNonFuel(ProductCode.Wipers, UnitOfMeasure.OtherOrUnknown, new BigDecimal("2"), new BigDecimal("15"), new BigDecimal("30"));
        productData.addNonFuel(ProductCode.Brake_Service, UnitOfMeasure.OtherOrUnknown, new BigDecimal("2"), new BigDecimal("11"), new BigDecimal("22"));
        productData.addNonFuel(ProductCode.Car_Wash, UnitOfMeasure.OtherOrUnknown, new BigDecimal("2"), new BigDecimal("11.5"), new BigDecimal("23"));
        productData.addNonFuel(ProductCode.Filters, UnitOfMeasure.OtherOrUnknown, new BigDecimal("3"), new BigDecimal("15.50"), new BigDecimal("46.50"));


        Transaction response = track.charge(new BigDecimal(10))
                .withCurrency("USD")
                .withFleetData(fleetData)
                .withProductData(productData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1200", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("200", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    // only 1 fuel product
    @Test
    public void test_voyager_rollup_1fuelproducts() throws ApiException {
        track = TestCards.VoyagerSwipe();
        productData.addFuel("04", UnitOfMeasure.Gallons, new BigDecimal("1"), new BigDecimal("10"), new BigDecimal("10"));
        Transaction response = track.charge(new BigDecimal(10))
                .withCurrency("USD")
                .withFleetData(fleetData)
                .withProductData(productData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1200", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("200", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    // only non fuel product
    @Test
    public void test_voyager_rollup_nonfuel_products_7() throws ApiException {
        track = TestCards.VoyagerSwipe();
        productData.addFuel(ProductCode.CNG_Gas, UnitOfMeasure.Kilograms, new BigDecimal("3"), new BigDecimal("10"), new BigDecimal("30"));
        productData.addNonFuel(ProductCode.Tires, UnitOfMeasure.OtherOrUnknown, new BigDecimal("2"), new BigDecimal("12"), new BigDecimal("24"));
        productData.addNonFuel(ProductCode.Oil_Change, UnitOfMeasure.Liters, new BigDecimal("2"), new BigDecimal("14"), new BigDecimal("28"));
        productData.addNonFuel(ProductCode.Batteries, UnitOfMeasure.Units, new BigDecimal("13"), new BigDecimal("2"), new BigDecimal("26"));
        productData.addNonFuel(ProductCode.Wipers, UnitOfMeasure.Units, new BigDecimal("2"), new BigDecimal("15"), new BigDecimal("30"));
        productData.addNonFuel(ProductCode.Brake_Service, UnitOfMeasure.Pounds, new BigDecimal("2"), new BigDecimal("11"), new BigDecimal("22"));
        productData.addNonFuel(ProductCode.Car_Wash, UnitOfMeasure.OtherOrUnknown, new BigDecimal("10"), new BigDecimal("11.5"), new BigDecimal("115"));
        productData.addNonFuel(ProductCode.Filters, UnitOfMeasure.CaseOrCarton, new BigDecimal("3"), new BigDecimal("15.50"), new BigDecimal("46.50"));

        Transaction response = track.charge(new BigDecimal(10))
                .withCurrency("USD")
                .withFleetData(fleetData)
                .withProductData(productData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1200", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("200", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    @Test
    public void test_voyager_rollup_2fuelproducts() throws ApiException {
        track = TestCards.VoyagerSwipe();
        productData.addFuel("04", UnitOfMeasure.Gallons, new BigDecimal("1"), new BigDecimal("10"), new BigDecimal("10"));
        productData.addFuel(ProductCode.CNG_Gas, UnitOfMeasure.Kilograms, new BigDecimal("3"), new BigDecimal("10"), new BigDecimal("30"));
        productData.addNonFuel(ProductCode.Tires, UnitOfMeasure.OtherOrUnknown, new BigDecimal("2"), new BigDecimal("12"), new BigDecimal("24"));
        productData.addNonFuel(ProductCode.Oil_Change, UnitOfMeasure.OtherOrUnknown, new BigDecimal("2"), new BigDecimal("14"), new BigDecimal("28"));
        productData.addNonFuel(ProductCode.Batteries, UnitOfMeasure.OtherOrUnknown, new BigDecimal("2"), new BigDecimal("13"), new BigDecimal("26"));
        productData.addNonFuel(ProductCode.Wipers, UnitOfMeasure.OtherOrUnknown, new BigDecimal("2"), new BigDecimal("15"), new BigDecimal("30"));
        productData.addNonFuel(ProductCode.Brake_Service, UnitOfMeasure.OtherOrUnknown, new BigDecimal("2"), new BigDecimal("11"), new BigDecimal("22"));
        productData.addNonFuel(ProductCode.Car_Wash, UnitOfMeasure.OtherOrUnknown, new BigDecimal("2"), new BigDecimal("11.5"), new BigDecimal("23"));
        productData.addNonFuel(ProductCode.Filters, UnitOfMeasure.OtherOrUnknown, new BigDecimal("3"), new BigDecimal("15.50"), new BigDecimal("46.50"));

        UnsupportedOperationException exception = assertThrows(
                UnsupportedOperationException.class,
                () -> track.charge(new BigDecimal(10))
                        .withCurrency("USD")
                        .withFleetData(fleetData)
                        .withProductData(productData)
                        .execute()
        );

        assertEquals("Number of Fuel product should not more than 1", exception.getMessage());
    }

    // no rollup for 6 products with discount
    @Test
    public void test_voyager_norollup_6products_withdiscount() throws ApiException {
        track = TestCards.VoyagerSwipe();
        fleetData.setServicePrompt("02");
        fleetData.setOdometerReading("111");
        fleetData.setDriverId("11411");
        productData.addFuel("04", UnitOfMeasure.Gallons, new BigDecimal("1"), new BigDecimal("10"), new BigDecimal("10"));
        productData.addNonFuel(ProductCode.Tires, UnitOfMeasure.OtherOrUnknown, new BigDecimal("2"), new BigDecimal("12"), new BigDecimal("24"));
        productData.addNonFuel(ProductCode.Oil_Change, UnitOfMeasure.OtherOrUnknown, new BigDecimal("2"), new BigDecimal("14"), new BigDecimal("28"));
        productData.addNonFuel(ProductCode.Batteries, UnitOfMeasure.OtherOrUnknown, new BigDecimal("2"), new BigDecimal("13"), new BigDecimal("26"));
        productData.addNonFuel("35", UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("23"), new BigDecimal("23"));
        productData.addNonFuel("36", UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("25"), new BigDecimal("25"));


        Transaction response = track.charge(new BigDecimal(40))
                .withCurrency("USD")
                .withFleetData(fleetData)
                .withProductData(productData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1200", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("200", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    //  rollup nonfuel for more than 6 products with discount
    @Test
    public void test_voyager_rollup_6products_withdiscount() throws ApiException {
        track = TestCards.VoyagerSwipe();
        fleetData.setServicePrompt("02");
        fleetData.setOdometerReading("111");
        fleetData.setDriverId("11411");
        productData.addFuel("04", UnitOfMeasure.Gallons, new BigDecimal("1"), new BigDecimal("10"), new BigDecimal("10"));
        productData.addNonFuel(ProductCode.Tires, UnitOfMeasure.OtherOrUnknown, new BigDecimal("2"), new BigDecimal("12"), new BigDecimal("24"));
        productData.addNonFuel(ProductCode.Oil_Change, UnitOfMeasure.OtherOrUnknown, new BigDecimal("2"), new BigDecimal("14"), new BigDecimal("28"));
        productData.addNonFuel(ProductCode.Batteries, UnitOfMeasure.OtherOrUnknown, new BigDecimal("2"), new BigDecimal("13"), new BigDecimal("26"));
        productData.addNonFuel(ProductCode.Wipers, UnitOfMeasure.OtherOrUnknown, new BigDecimal("2"), new BigDecimal("15"), new BigDecimal("30"));
        productData.addNonFuel(ProductCode.Brake_Service, UnitOfMeasure.OtherOrUnknown, new BigDecimal("2"), new BigDecimal("11"), new BigDecimal("22"));
        productData.addNonFuel("35", UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("23"), new BigDecimal("23"));
        productData.addNonFuel("36", UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("25"), new BigDecimal("25"));


        Transaction response = track.charge(new BigDecimal(92))
                .withCurrency("USD")
                .withFleetData(fleetData)
                .withProductData(productData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1200", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("200", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
    }

    @Test
    public void test_voyager_authorize_Capture_product_1F5NF_7() throws ApiException {
        track = TestCards.VoyagerSwipe();
        ProductData productData = new ProductData(ServiceLevel.FullServe, ProductCodeSet.IssuerSpecific);
        productData.addFuel("04", UnitOfMeasure.Gallons, new BigDecimal("1"), new BigDecimal("10"), new BigDecimal("10"));
        productData.addNonFuel(ProductCode.Tires, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("12"), new BigDecimal("30"));
        productData.addNonFuel(ProductCode.Oil_Change, UnitOfMeasure.OtherOrUnknown, new BigDecimal("1"), new BigDecimal("14"), new BigDecimal("50"));
        productData.addNonFuel(ProductCode.Lamps, UnitOfMeasure.OtherOrUnknown, new BigDecimal("2"), new BigDecimal("12"), new BigDecimal("24"));
        productData.addNonFuel(ProductCode.Oil_Change, UnitOfMeasure.Liters, new BigDecimal("2"), new BigDecimal("14"), new BigDecimal("28"));
        productData.addNonFuel(ProductCode.Batteries, UnitOfMeasure.Units, new BigDecimal("13"), new BigDecimal("2"), new BigDecimal("26"));
        productData.addNonFuel(ProductCode.Wipers, UnitOfMeasure.Units, new BigDecimal("2"), new BigDecimal("15"), new BigDecimal("30"));
        productData.addNonFuel(ProductCode.Brake_Service, UnitOfMeasure.OtherOrUnknown, new BigDecimal("17"), new BigDecimal("10"), new BigDecimal("170"));

        Transaction response = track.authorize(new BigDecimal("368"), true)
                .withCurrency("USD")
                .withProductData(productData)
                .withFleetData(fleetData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1100", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("101", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());

        NtsData ntsData = new NtsData();
        response.setNtsData(ntsData);
        Transaction capture = response.capture(new BigDecimal("368"))
                .withCurrency("USD")
                .withProductData(productData)
                .withFleetData(fleetData)
                .execute();
        assertNotNull(capture);
    }

    @Test
    public void test_voyager_rollup_token_Issue_26() throws ApiException {
        track = TestCards.VoyagerSwipe();
        fleetData.setServicePrompt("02");
        fleetData.setOdometerReading("111");
        fleetData.setDriverId("11411");

        ProductData productData = new ProductData(ServiceLevel.Other_NonFuel, ProductCodeSet.IssuerSpecific,ProductDataFormat.GlobalPaymentsStandardFormat);
        // Entries are sorted by amount (desc); 7 non-fuel products > 6 max, so the last two (40, 41) roll up into Voyager misc code 33.
        productData.addNonFuel("33", UnitOfMeasure.Units, new BigDecimal("7"), new BigDecimal("4.00"), new BigDecimal("27.00"));
        productData.addNonFuel("23", UnitOfMeasure.Units, new BigDecimal("6"), new BigDecimal("2.00"), new BigDecimal("12.00"));
        productData.addNonFuel("14", UnitOfMeasure.Units, new BigDecimal("4"), new BigDecimal("2.00"), new BigDecimal("8.00"));
        productData.addNonFuel("43", UnitOfMeasure.Units, new BigDecimal("3"), new BigDecimal("2.00"), new BigDecimal("6.00"));
        productData.addNonFuel("34", UnitOfMeasure.Units, new BigDecimal("1"), new BigDecimal("5.96"), new BigDecimal("5.96"));
        productData.addNonFuel("40", UnitOfMeasure.Units, new BigDecimal("1"), new BigDecimal("4.00"), new BigDecimal("4.00"));
        productData.addNonFuel("41", UnitOfMeasure.Units, new BigDecimal("1"), new BigDecimal("4.00"), new BigDecimal("4.00"));

        String expectedDE63 = "02O00633\\U07\\2400\\2700\\23\\U06\\2200\\1200\\14\\U04\\2200\\800\\43\\U03\\2200\\600\\34\\U01\\2596\\596\\33\\U02\\\\800\\";
        Transaction response = track.charge(new BigDecimal("66.96"))
                .withCurrency("USD")
                .withFleetData(fleetData)
                .withProductData(productData)
                .withUniqueDeviceId("2112")
                .execute();
        assertNotNull(response);

        // check DE 63 product data (without the LLL length prefix "100")
        assertEquals(expectedDE63,
                productData.toDataElement().toString());

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1200", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("200", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());
        assertNotNull(response.getTransactionToken());

        Transaction resubmitDataCollect = NetworkService.resubmitDataCollect(response.getTransactionToken())
                .withCurrency("USD")
                .withForceToHost(true)
                .execute();

        assertNotNull(resubmitDataCollect);
        assertEquals(resubmitDataCollect.getResponseMessage(), "000", resubmitDataCollect.getResponseCode());
    }

    @Test
    public void test_voyager_rollup_token_DE63_matches_transaction() {
        ProductData productData = new ProductData(ServiceLevel.Other_NonFuel, ProductCodeSet.IssuerSpecific, ProductDataFormat.GlobalPaymentsStandardFormat);
        productData.addNonFuel("33", UnitOfMeasure.Units, new BigDecimal("7"), new BigDecimal("4.00"), new BigDecimal("27.00"));
        productData.addNonFuel("23", UnitOfMeasure.Units, new BigDecimal("6"), new BigDecimal("2.00"), new BigDecimal("12.00"));
        productData.addNonFuel("14", UnitOfMeasure.Units, new BigDecimal("4"), new BigDecimal("2.00"), new BigDecimal("8.00"));
        productData.addNonFuel("43", UnitOfMeasure.Units, new BigDecimal("3"), new BigDecimal("2.00"), new BigDecimal("6.00"));
        productData.addNonFuel("34", UnitOfMeasure.Units, new BigDecimal("1"), new BigDecimal("5.96"), new BigDecimal("5.96"));
        productData.addNonFuel("40", UnitOfMeasure.Units, new BigDecimal("1"), new BigDecimal("4.00"), new BigDecimal("4.00"));
        productData.addNonFuel("41", UnitOfMeasure.Units, new BigDecimal("1"), new BigDecimal("4.00"), new BigDecimal("4.00"));

        // DE 63 exactly as the original charge serialises it (Voyager fleet rollup applied by the connector).
        DE63_ProductData requestedDE63 = productData.toDataElement();
        requestedDE63.setCardType("VoyagerFleet");
        String originalDE63 = requestedDE63.toString();

        // Sanity check: requested vs expected DE 63 check
        String expectedDE63 = "02O00633\\U07\\2400\\2700\\23\\U06\\2200\\1200\\14\\U04\\2200\\800\\43\\U03\\2200\\600\\34\\U01\\2596\\596\\33\\U02\\\\800\\";
        assertEquals(expectedDE63, originalDE63);

        // Token round trip: the resubmit/data-collect decodes the stored DE 63 (fromByteArray)
        // and re-serialises it (toByteArray) - this is the DE 63 that goes out on the transaction.
        DE63_ProductData reconstructed = new DE63_ProductData().fromByteArray(originalDE63.getBytes());
        String reconstructedTokenDE63 = reconstructed.toString();

        // The DE 63 on the resubmitted transaction(tokenized) must match the DE 63 from the original charge.
        assertEquals(originalDE63, reconstructedTokenDE63);
        assertEquals(6, reconstructed.getProductCount());
    }

    @Test
    public void test_VisaFleet_Authorize_CapableVisaFleet2dot0() throws ApiException {
//        DE62 NPC.11
        acceptorConfig.setCapableVisaFleetTwoPointO(true);
//        DE48-33.7 and DE48-33.8
        acceptorConfig.setSupportVisaFleet2dot0(PurchaseType.FuelAndNonFuel);
        acceptorConfig.setSupportTerminalPurchaseRestriction(PurchaseRestrictionCapability.CHIPBASEDPRODUCTRESTRICTION);

        track = TestCards.VisaFleetSwipe();
        fleetData.setServicePrompt("00");
        productData.addFuel("04", UnitOfMeasure.Gallons, new BigDecimal("1"), new BigDecimal("10"), new BigDecimal("10"));
        productData.addNonFuel(ProductCode.Batteries, UnitOfMeasure.Units, new BigDecimal("1"), new BigDecimal("5"), new BigDecimal("5"));

        Transaction authResponse = track.authorize(new BigDecimal("15"))
                .withCurrency("USD")
                .withFleetData(fleetData)
                .withProductData(productData)
                .execute();
        assertNotNull(authResponse);
        assertEquals("000", authResponse.getResponseCode());

        // Check message data
        PriorMessageInformation pmi = authResponse.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1100", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("100", pmi.getFunctionCode());
    }

    @Test
    public void test_legacy_VisaFleet_Sale_Not_CapableVisaFleet2dot0() throws ApiException {
//        DE62 NPC.11
        acceptorConfig.setCapableVisaFleetTwoPointO(false);
//        DE48-33.7 and DE48-33.8
        acceptorConfig.setSupportVisaFleet2dot0(PurchaseType.FuelAndNonFuel);
        acceptorConfig.setSupportTerminalPurchaseRestriction(PurchaseRestrictionCapability.CHIPBASEDPRODUCTRESTRICTION);
        track = TestCards.VisaFleetSwipe();
        fleetData.setServicePrompt("00");
        productData.addFuel("04", UnitOfMeasure.Gallons, new BigDecimal("1"), new BigDecimal("10"), new BigDecimal("10"));
        productData.addNonFuel(ProductCode.Batteries, UnitOfMeasure.Units, new BigDecimal("1"), new BigDecimal("5"), new BigDecimal("5"));

        Transaction saleResponse = track.charge(new BigDecimal("15"))
                .withCurrency("USD")
                .withFleetData(fleetData)
                .withProductData(productData)
                .execute();
        assertNotNull(saleResponse);
        assertEquals("000", saleResponse.getResponseCode());

        // Check message data
        PriorMessageInformation salePmi = saleResponse.getMessageInformation();
        assertNotNull(salePmi);
        assertEquals("1200", salePmi.getMessageTransactionIndicator());
        assertEquals("000900", salePmi.getProcessingCode());
        assertEquals("200", salePmi.getFunctionCode());
    }

    @Test
public void test_VisaFleet_Sale_CapableVisaFleet2dot0() throws ApiException {
//        DE62 NPC.11
    acceptorConfig.setCapableVisaFleetTwoPointO(true);
//        DE48-33.7 and DE48-33.8
    acceptorConfig.setSupportVisaFleet2dot0(PurchaseType.FuelAndNonFuel);
    acceptorConfig.setSupportTerminalPurchaseRestriction(PurchaseRestrictionCapability.CHIPBASEDPRODUCTRESTRICTION);
    track = TestCards.VisaFleetSwipe();
    fleetData.setServicePrompt("00");
    productData.addFuel("04", UnitOfMeasure.Gallons, new BigDecimal("1"), new BigDecimal("10"), new BigDecimal("10"));
    productData.addNonFuel(ProductCode.Batteries, UnitOfMeasure.Units, new BigDecimal("1"), new BigDecimal("5"), new BigDecimal("5"));

    UnsupportedTransactionException exception = assertThrows(
            UnsupportedTransactionException.class,
            () -> track.charge(new BigDecimal("15"))
                    .withCurrency("USD")
                    .withFleetData(fleetData)
                    .withProductData(productData)
                    .execute()
    );

    assertEquals("Visa Fleet 2.0 does not support sale transaction", exception.getMessage());
}

    @Test
    public void test_MasterCardFleet_Authorize_CapableVisaFleet2dot0() throws ApiException {
//        DE62 NPC.11
        acceptorConfig.setCapableVisaFleetTwoPointO(true);
//        DE48-33.7 and DE48-33.8
        acceptorConfig.setSupportVisaFleet2dot0(PurchaseType.FuelAndNonFuel);
        acceptorConfig.setSupportTerminalPurchaseRestriction(PurchaseRestrictionCapability.CHIPBASEDPRODUCTRESTRICTION);

        track = TestCards.MasterCardFleetSwipe();
        fleetData.setServicePrompt("00");
        productData.addFuel("04", UnitOfMeasure.Gallons, new BigDecimal("1"), new BigDecimal("10"), new BigDecimal("10"));
        productData.addNonFuel(ProductCode.Batteries, UnitOfMeasure.Units, new BigDecimal("1"), new BigDecimal("5"), new BigDecimal("5"));

        Transaction authResponse = track.authorize(new BigDecimal("15"),true)
                .withCurrency("USD")
                .withFleetData(fleetData)
                .withProductData(productData)
                .execute();
        assertNotNull(authResponse);
        assertEquals("000", authResponse.getResponseCode());

        // Check message data
        PriorMessageInformation pmi = authResponse.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1100", pmi.getMessageTransactionIndicator());
        assertEquals("000900", pmi.getProcessingCode());
        assertEquals("101", pmi.getFunctionCode());
    }

    @Test
    public void test_MasterCardFleet_Sale_CapableVisaFleet2dot0() throws ApiException {
        // DE62 NPC.11
        acceptorConfig.setCapableVisaFleetTwoPointO(true);
        // DE48-33.7 and DE48-33.8
        acceptorConfig.setSupportVisaFleet2dot0(PurchaseType.FuelAndNonFuel);
        acceptorConfig.setSupportTerminalPurchaseRestriction(PurchaseRestrictionCapability.CHIPBASEDPRODUCTRESTRICTION);

        track = TestCards.MasterCardFleetSwipe();
        fleetData.setServicePrompt("00");
        productData.addFuel("04", UnitOfMeasure.Gallons, new BigDecimal("1"), new BigDecimal("10"), new BigDecimal("10"));
        productData.addNonFuel(ProductCode.Batteries, UnitOfMeasure.Units, new BigDecimal("1"), new BigDecimal("5"), new BigDecimal("5"));

        Transaction saleResponse = track.charge(new BigDecimal("15"))
                .withCurrency("USD")
                .withFleetData(fleetData)
                .withProductData(productData)
                .execute();
        assertNotNull(saleResponse);
        assertEquals("000", saleResponse.getResponseCode());

        // Check message data
        PriorMessageInformation salePmi = saleResponse.getMessageInformation();
        assertNotNull(salePmi);
        assertEquals("1200", salePmi.getMessageTransactionIndicator());
        assertEquals("000900", salePmi.getProcessingCode());
        assertEquals("200", salePmi.getFunctionCode());
    }


    @Test
    public void test_08_visaFleet_refund_resubmit() throws ApiException {
        track = TestCards.VisaFleetSwipe();

        acceptorConfig.setSupportVisaFleet2dot0(PurchaseType.FuelAndNonFuel);

        ProductData productData = new ProductData(ServiceLevel.FullServe, ProductCodeSet.IssuerSpecific, ProductDataFormat.GlobalPaymentsStandardFormat);
        productData.addFuel("01", UnitOfMeasure.Gallons, new BigDecimal("10.0000"), new BigDecimal("2.5000"), new BigDecimal("25.0000"));

        productData.addNonFuel("60", UnitOfMeasure.Units, new BigDecimal("1.0000"), new BigDecimal("10.00"), new BigDecimal("10.0000"));
        productData.addNonFuel("61", UnitOfMeasure.Units, new BigDecimal("2.0000"), new BigDecimal("8.00"), new BigDecimal("16.0000"));
        productData.addNonFuel("62", UnitOfMeasure.Units, new BigDecimal("1.0000"), new BigDecimal("6.00"), new BigDecimal("6.0000"));
        productData.addNonFuel("63", UnitOfMeasure.Units, new BigDecimal("1.0000"), new BigDecimal("5.00"), new BigDecimal("5.0000"));

        FleetData fleetData = new FleetData();
        fleetData.setDriverId("123456");
        fleetData.setOdometerReading("221123");

        Transaction rebuild = Transaction.fromBuilder()
                .withAuthorizationCode("TYPE04")
                .withNtsData(new NtsData())
                .withPaymentMethod(track)
                .build();

        Transaction response = rebuild.refund(new BigDecimal("75"))
                .withCurrency("USD")
                .withFleetData(fleetData)
                .withProductData(productData)
                .execute();
        assertNotNull(response);

        // check message data
        PriorMessageInformation pmi = response.getMessageInformation();
        assertNotNull(pmi);
        assertEquals("1220", pmi.getMessageTransactionIndicator());
        assertEquals("200009", pmi.getProcessingCode());
        assertEquals("200", pmi.getFunctionCode());

        // check response
        assertEquals("000", response.getResponseCode());

        Transaction resubmitDataCollect = NetworkService.resubmitDataCollect(response.getTransactionToken())
                .withCurrency("USD")
                .withForceToHost(true)
                .execute();

        assertNotNull(resubmitDataCollect);
        assertEquals(resubmitDataCollect.getResponseMessage(), "000", resubmitDataCollect.getResponseCode());
    }

}
