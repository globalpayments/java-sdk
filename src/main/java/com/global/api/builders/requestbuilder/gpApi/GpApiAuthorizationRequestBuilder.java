package com.global.api.builders.requestbuilder.gpApi;

import com.global.api.builders.AuthorizationBuilder;
import com.global.api.entities.*;
import com.global.api.entities.enums.*;
import com.global.api.entities.exceptions.GatewayException;
import com.global.api.entities.exceptions.UnsupportedTransactionException;
import com.global.api.entities.gpApi.GpApiRequest;
import com.global.api.gateways.GpApiConnector;
import com.global.api.gateways.OpenBankingProvider;
import com.global.api.paymentMethods.*;
import com.global.api.utils.*;
import com.global.api.utils.masking.ElementToMask;
import com.global.api.utils.masking.MaskValueUtil;
import lombok.var;

import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;

import static com.global.api.builders.requestbuilder.gpApi.GpApiManagementRequestBuilder.getDccId;
import static com.global.api.entities.enums.TransactionType.Refund;
import static com.global.api.gateways.GpApiConnector.getDateIfNotNull;
import static com.global.api.gateways.GpApiConnector.getValueIfNotNull;
import static com.global.api.utils.EnumUtils.mapDigitalWalletType;
import static com.global.api.utils.StringUtils.isNullOrEmpty;
import static com.global.api.utils.StringUtils.toNumeric;

public class GpApiAuthorizationRequestBuilder implements IRequestBuilder<AuthorizationBuilder> {

    private static final Set<String> CASHPRESSO_SUPPORTED_COUNTRIES = new HashSet<>(Arrays.asList("DE", "AT"));
    private static final BigDecimal CASHPRESSO_PAY_IN_3_MIN_MINOR_UNITS = new BigDecimal("15000");
    private final Map<String, String> maskedData = new HashMap<>();

    @Override
    public GpApiRequest buildRequest(AuthorizationBuilder builder, GpApiConnector gateway) throws GatewayException, UnsupportedTransactionException {
        String merchantUrl = GpApiRequest.getMerchantUrl(gateway.getGpApiConfig());
        JsonDoc paymentMethod =
                new JsonDoc()
                        .set("entry_mode", getEntryMode(builder, gateway.getGpApiConfig().getChannel().getValue()));// [MOTO, ECOM, IN_APP, CHIP, SWIPE, MANUAL, CONTACTLESS_CHIP, CONTACTLESS_SWIPE]

        if (builder.getPayerDetails() != null && (!StringUtils.isNullOrEmpty(builder.getPayerDetails().getFirstName()) || !StringUtils.isNullOrEmpty(builder.getPayerDetails().getLastName()))) {
            paymentMethod.set("first_name", builder.getPayerDetails().getFirstName())
                    .set("last_name", builder.getPayerDetails().getLastName());
        }

        paymentMethod.set("narrative", !StringUtils.isNullOrEmpty(builder.getDynamicDescriptor()) ? builder.getDynamicDescriptor() : null);

        IPaymentMethod builderPaymentMethod = builder.getPaymentMethod();
        TransactionType builderTransactionType = builder.getTransactionType();
        TransactionModifier builderTransactionModifier = builder.getTransactionModifier();
        Address builderBillingAddress = builder.getBillingAddress();

        if (builderPaymentMethod instanceof CreditCardData && (builderTransactionModifier == TransactionModifier.EncryptedMobile || builderTransactionModifier == TransactionModifier.DecryptedMobile)) {
            JsonDoc digitalWallet = new JsonDoc();
            CreditCardData creditCardData = (CreditCardData) builderPaymentMethod;

            //Digital Wallet
            if (builderTransactionModifier == TransactionModifier.EncryptedMobile) {
                var payment_token = new JsonDoc();

                switch (creditCardData.getMobileType()) {
                    case CLICK_TO_PAY:
                        payment_token.set("data", creditCardData.getToken());
                        break;

                    default:
                        payment_token = JsonDoc.parse(creditCardData.getToken());
                        break;
                }

                digitalWallet
                        .set("payment_token", payment_token);
            } else if (builderTransactionModifier == TransactionModifier.DecryptedMobile) {
                DigitalWalletTokenFormat tokenFormat = DigitalWalletTokenFormat.CARD_NUMBER;
                digitalWallet
                        .set("token", creditCardData.getToken())
                        .set("token_format", tokenFormat.getValue())
                        .set("expiry_month", creditCardData.getExpMonth() != null ? StringUtils.padLeft(creditCardData.getExpMonth(), 2, '0') : null)
                        .set("expiry_year", creditCardData.getExpYear() != null ? StringUtils.padLeft(creditCardData.getExpYear(), 4, '0').substring(2, 4) : null)
                        .set("cryptogram", creditCardData.getCryptogram())
                        .set("eci", creditCardData.getEci())
                        .set("avs_address", builderBillingAddress != null ? builderBillingAddress.getStreetAddress1() : "")
                        .set("avs_postal_code", builderBillingAddress != null ? builderBillingAddress.getPostalCode() : "");

                maskedData.putAll(
                        MaskValueUtil.hideValues(
                                new ElementToMask("payment_method.digital_wallet.expiry_month", digitalWallet.getString("expiry_month")),
                                new ElementToMask("payment_method.digital_wallet.expiry_year", digitalWallet.getString("expiry_year"))
                        )
                );


            }
            digitalWallet.set("provider", mapDigitalWalletType(Target.GP_API, ((CreditCardData) builderPaymentMethod).getMobileType()));
            paymentMethod.set("digital_wallet", digitalWallet);
        } else {
            // CardData
            if (builderPaymentMethod instanceof ICardData) {
                ICardData cardData = (ICardData) builderPaymentMethod;

                JsonDoc card = new JsonDoc();
                card.set("number", cardData.getNumber());
                card.set("expiry_month", cardData.getExpMonth() != null ? StringUtils.padLeft(cardData.getExpMonth().toString(), 2, '0') : null);
                card.set("expiry_year", cardData.getExpYear() != null ? cardData.getExpYear().toString().substring(2, 4) : null);
                //card.set("track", "");
                card.set("tag", builder.getTagData());
                card.set("cvv", cardData.getCvn());
                card.set("avs_address", builderBillingAddress != null ? builderBillingAddress.getStreetAddress1() : "");
                card.set("avs_postal_code", builderBillingAddress != null ? builderBillingAddress.getPostalCode() : "");
                card.set("authcode", builder.getOfflineAuthCode());
                card.set("brand_reference", builder.getCardBrandTransactionId());

                card.set("chip_condition", builder.getEmvChipCondition()); // [PREV_SUCCESS, PREV_FAILED]

                // Avoid setting transaction types requesting to: POST /payment-methods
                if (!(builderTransactionType == TransactionType.Tokenize || builderTransactionType == TransactionType.Verify)) {
                    card.set("cvv_indicator", !getValueIfNotNull(cardData.getCvnPresenceIndicator()).equals("0") ? getCvvIndicator(cardData.getCvnPresenceIndicator()) : null); // [ILLEGIBLE, NOT_PRESENT, PRESENT]
                    card.set("funding", builderPaymentMethod.getPaymentMethodType() == PaymentMethodType.Debit ? "DEBIT" : "CREDIT"); // [DEBIT, CREDIT]
                }

                boolean hasToken = false;
                if (builderPaymentMethod instanceof ITokenizable) {
                    ITokenizable tokenData = (ITokenizable) builderPaymentMethod;
                    hasToken = (tokenData != null) && !StringUtils.isNullOrEmpty(tokenData.getToken());

                }

                if (!hasToken) {
                    paymentMethod.set("card", card);

                    maskedData.putAll(
                            MaskValueUtil.hideValues(
                                    new ElementToMask("payment_method.card.number", card.getString("number"), 4, 6),
                                    new ElementToMask("payment_method.card.cvv", card.getString("cvv")),
                                    new ElementToMask("payment_method.card.expiry_month", card.getString("expiry_month")),
                                    new ElementToMask("payment_method.card.expiry_year", card.getString("expiry_year"))
                            )
                    );
                }
                // Brand reference when card was tokenized
                else {
                    JsonDoc brand =
                            new JsonDoc()
                                    .set("brand_reference", builder.getCardBrandTransactionId());
                    if (!brand.getKeys().isEmpty()) {
                        paymentMethod.set("card", brand);
                    }
                }

                if (builderTransactionType == TransactionType.Tokenize) {
                    JsonDoc tokenizationData = new JsonDoc();
                    tokenizationData.set("account_name", gateway.getGpApiConfig().getAccessTokenInfo().getTokenizationAccountName());
                    tokenizationData.set("account_id", gateway.getGpApiConfig().getAccessTokenInfo().getTokenizationAccountID());
                    tokenizationData.set("name", builder.getDescription() != null ? builder.getDescription() : "");
                    JsonDoc payer = new JsonDoc();
                    payer.set("id", builder.getCustomerId() != null ? builder.getCustomerId() : "");
                    tokenizationData.set("payer", payer);
                    tokenizationData.set("reference", isNullOrEmpty(builder.getClientTransactionId()) ? java.util.UUID.randomUUID().toString() : builder.getClientTransactionId());
                    tokenizationData.set("usage_mode", builder.getPaymentMethodUsageMode());
                    tokenizationData.set("card", card);
                    if (builderPaymentMethod instanceof CreditCardData) {
                        CvvPresent cvvPresent = ((CreditCardData) builderPaymentMethod).getCvvPresent();
                        if (cvvPresent != null) {
                            tokenizationData.set("cvv_present", cvvPresent.name());
                        }
                    }

                    maskedData.putAll(
                            MaskValueUtil.hideValues(
                                    new ElementToMask("card.number", card.getString("number")),
                                    new ElementToMask("card.cvv", card.getString("cvv")),
                                    new ElementToMask("card.expiry_month", card.getString("expiry_month")),
                                    new ElementToMask("card.expiry_year", card.getString("expiry_year"))
                            )
                    );

                    return (GpApiRequest)
                            new GpApiRequest()
                                    .setVerb(GpApiRequest.HttpMethod.Post)
                                    .setEndpoint(merchantUrl + GpApiRequest.PAYMENT_METHODS_ENDPOINT)
                                    .setRequestBody(tokenizationData.toString())
                                    .setMaskedData(maskedData);

                } else if (builderTransactionType == TransactionType.DccRateLookup) {
                    // tokenized payment method
                    if (builderPaymentMethod instanceof ITokenizable) {
                        String token = ((ITokenizable) builderPaymentMethod).getToken();
                        if (!StringUtils.isNullOrEmpty(token)) {
                            paymentMethod.set("id", token);
                        }
                    }

                    var requestData =
                            new JsonDoc()
                                    .set("account_name", gateway.getGpApiConfig().getAccessTokenInfo().getTransactionProcessingAccountName())
                                    .set("account_id", gateway.getGpApiConfig().getAccessTokenInfo().getTransactionProcessingAccountID())
                                    .set("channel", gateway.getGpApiConfig().getChannel())
                                    .set("reference", isNullOrEmpty(builder.getClientTransactionId()) ? java.util.UUID.randomUUID().toString() : builder.getClientTransactionId())
                                    .set("amount", StringUtils.toNumeric(builder.getAmount()))
                                    .set("currency", builder.getCurrency())
                                    .set("country", gateway.getGpApiConfig().getCountry())
                                    .set("payment_method", paymentMethod);

                    return (GpApiRequest)
                            new GpApiRequest()
                                    .setVerb(GpApiRequest.HttpMethod.Post)
                                    .setEndpoint(merchantUrl + GpApiRequest.DCC_ENDPOINT)
                                    .setRequestBody(requestData.toString())
                                    .setMaskedData(maskedData);

                } else if (builderTransactionType == TransactionType.Verify) {
                    if (builder.isRequestMultiUseToken() && StringUtils.isNullOrEmpty(((ITokenizable) builderPaymentMethod).getToken())) {
                        JsonDoc tokenizationData = new JsonDoc();
                        tokenizationData.set("account_name", gateway.getGpApiConfig().getAccessTokenInfo().getTokenizationAccountName());
                        tokenizationData.set("account_id", gateway.getGpApiConfig().getAccessTokenInfo().getTokenizationAccountID());
                        tokenizationData.set("reference", isNullOrEmpty(builder.getClientTransactionId()) ? java.util.UUID.randomUUID().toString() : builder.getClientTransactionId());
                        tokenizationData.set("usage_mode", builder.getPaymentMethodUsageMode());
                        tokenizationData.set("fingerprint_mode", builder.getCustomerData() != null ? builder.getCustomerData().getDeviceFingerPrint() : null);
                        tokenizationData.set("card", card);

                        maskedData.putAll(
                                MaskValueUtil.hideValues(
                                        new ElementToMask("card.number", card.getString("number"), 4, 6),
                                        new ElementToMask("card.cvv", card.getString("cvv")),
                                        new ElementToMask("card.expiry_month", card.getString("expiry_month")),
                                        new ElementToMask("card.expiry_year", card.getString("expiry_year"))
                                )
                        );

                        return (GpApiRequest)
                                new GpApiRequest()
                                        .setVerb(GpApiRequest.HttpMethod.Post)
                                        .setEndpoint(merchantUrl + GpApiRequest.PAYMENT_METHODS_ENDPOINT)
                                        .setRequestBody(tokenizationData.toString())
                                        .setMaskedData(maskedData);

                    } else {
                        JsonDoc verificationData =
                                new JsonDoc()
                                        .set("account_name", gateway.getGpApiConfig().getAccessTokenInfo().getTransactionProcessingAccountName())
                                        .set("account_id", gateway.getGpApiConfig().getAccessTokenInfo().getTransactionProcessingAccountID())
                                        .set("channel", gateway.getGpApiConfig().getChannel())
                                        .set("reference", isNullOrEmpty(builder.getClientTransactionId()) ? java.util.UUID.randomUUID().toString() : builder.getClientTransactionId())
                                        .set("currency", builder.getCurrency())
                                        .set("country", gateway.getGpApiConfig().getCountry())
                                        .set("payment_method", paymentMethod);

                        if (builder.getStoredCredential() != null) {
                            verificationData.set("initiator", EnumUtils.getMapping(Target.GP_API, builder.getStoredCredential().getInitiator()));
                            JsonDoc storedCredential = (new JsonDoc()).set("model", EnumUtils.getMapping(Target.GP_API, builder.getStoredCredential().getType())).set("reason", EnumUtils.getMapping(Target.GP_API, builder.getStoredCredential().getReason())).set("sequence", EnumUtils.getMapping(Target.GP_API, builder.getStoredCredential().getSequence()));
                            verificationData.set("stored_credential", storedCredential);
                        }

                        if (builderPaymentMethod instanceof ITokenizable) {
                            verificationData.remove("payment_method");
                            if (!StringUtils.isNullOrEmpty(((ITokenizable) builderPaymentMethod).getToken())) {
                                paymentMethod
                                        .set("entry_mode", getEntryMode(builder, gateway.getGpApiConfig().getChannel().getValue()))
                                        .set("id", ((ITokenizable) builderPaymentMethod).getToken())
                                        .set("fingerprint_mode", builder.getCustomerData() != null ? builder.getCustomerData().getDeviceFingerPrint() : null);
                            }

                            //Authentication
                            if (builderPaymentMethod instanceof CreditCardData) {
                                paymentMethod.set("name", ((CreditCardData) builderPaymentMethod).getCardHolderName());
                                ThreeDSecure secureEcom = ((CreditCardData) builderPaymentMethod).getThreeDSecure();
                                if (secureEcom != null) {
                                    var authentication = new JsonDoc().set("id", secureEcom.getServerTransactionId());
                                    paymentMethod.set("authentication", authentication);
                                }
                            }
                        }

                        verificationData.set("payment_method", paymentMethod);

                        return (GpApiRequest)
                                new GpApiRequest()
                                        .setVerb(GpApiRequest.HttpMethod.Post)
                                        .setEndpoint(merchantUrl + GpApiRequest.VERIFICATIONS_ENDPOINT)
                                        .setRequestBody(verificationData.toString())
                                        .setMaskedData(maskedData);
                    }
                }
            }

            // TrackData
            else if (builderPaymentMethod instanceof ITrackData) {
                ITrackData track = (ITrackData) builderPaymentMethod;
                JsonDoc card =
                        new JsonDoc()
                                .set("track", track.getValue())
                                .set("tag", builder.getTagData())
                                .set("track_number", track.getTrackNumber().equals(TrackNumber.TrackTwo) ? "2" : "1")
                                .set("avs_address", builderBillingAddress != null ? builderBillingAddress.getStreetAddress1() : "")
                                .set("avs_postal_code", builderBillingAddress != null ? builderBillingAddress.getPostalCode() : "")
                                .set("authcode", builder.getOfflineAuthCode());

                if(builder.getCommercialData() !=null && builder.getCommercialData().getCardType() != null){
                    card.set("category", builder.getCommercialData().getCardType());
                }

                if (builderTransactionType == TransactionType.Verify) {
                    paymentMethod.set("card", card);

                    JsonDoc verificationData = new JsonDoc()
                            .set("account_name", gateway.getGpApiConfig().getAccessTokenInfo().getTransactionProcessingAccountName())
                            .set("account_id", gateway.getGpApiConfig().getAccessTokenInfo().getTransactionProcessingAccountID())
                            .set("channel", gateway.getGpApiConfig().getChannel())
                            .set("reference", isNullOrEmpty(builder.getClientTransactionId()) ? UUID.randomUUID().toString() : builder.getClientTransactionId())
                            .set("currency", builder.getCurrency())
                            .set("country", gateway.getGpApiConfig().getCountry())
                            .set("payment_method", paymentMethod)
                            .set("fingerprint_mode", builder.getCustomerData() != null ? builder.getCustomerData().getDeviceFingerPrint() : null);

                    return (GpApiRequest)
                            new GpApiRequest()
                                    .setVerb(GpApiRequest.HttpMethod.Post)
                                    .setEndpoint(merchantUrl + GpApiRequest.VERIFICATIONS_ENDPOINT)
                                    .setRequestBody(verificationData.toString())
                                    .setMaskedData(maskedData);
                }

                if (builderTransactionType == TransactionType.Sale || builderTransactionType == TransactionType.Refund) {
                    if (StringUtils.isNullOrEmpty(track.getValue())) {
                        card.set("number", track.getPan());
                        card.set("expiry_month", track.getExpiry().substring(2, 4));
                        card.set("expiry_year", track.getExpiry().substring(0, 2));

                        maskedData.putAll(
                                MaskValueUtil.hideValues(
                                        new ElementToMask("payment_method.card.number", card.getString("number"), 4, 6),
                                        new ElementToMask("payment_method.card.expiry_month", card.getString("expiry_month")),
                                        new ElementToMask("payment_method.card.expiry_year", card.getString("expiry_year"))
                                )
                        );
                    }
                    if (StringUtils.isNullOrEmpty(builder.getTagData())) {
                        card.set("chip_condition", getChipCondition(builder.getEmvChipCondition())); // [PREV_SUCCESS, PREV_FAILED]
                    }
                }

                if (builderTransactionType == TransactionType.Sale) {
                    card.set("funding", builderPaymentMethod.getPaymentMethodType() == PaymentMethodType.Debit ? "DEBIT" : "CREDIT"); // [DEBIT, CREDIT]
                }

                paymentMethod.set("card", card);
            }

            // Tokenized Payment Method
            if (builderPaymentMethod instanceof ITokenizable) {
                String token = ((ITokenizable) builderPaymentMethod).getToken();
                if (!StringUtils.isNullOrEmpty(token)) {
                    paymentMethod.set("id", token);
                }
            }
        }
        // Payment Method Storage Mode
        if (builder.isRequestMultiUseToken()) {
            paymentMethod.set("storage_mode", "ON_SUCCESS");
        }

        // Pin Block
        if (builderPaymentMethod instanceof IPinProtected) {
            if (paymentMethod.get("card") != null) {
                paymentMethod.get("card").set("pin_block", ((IPinProtected) builderPaymentMethod).getPinBlock());
            }
        }

        // Authentication
        if (builderPaymentMethod instanceof CreditCardData) {
            CreditCardData creditCardData = (CreditCardData) builderPaymentMethod;
            paymentMethod.set("name", creditCardData.getCardHolderName());

            paymentMethod.set("fingerprint_mode", builder.getCustomerData() != null ? builder.getCustomerData().getDeviceFingerPrint() : null);

            ThreeDSecure secureEcom = creditCardData.getThreeDSecure();
            if (secureEcom != null) {
                HashMap<String, Object> threeDS = new HashMap<>();
                threeDS.put("exempt_status", secureEcom.getExemptStatus() != null ? secureEcom.getExemptStatus().getValue() : null);
                threeDS.put("eci", secureEcom.getEci());
                threeDS.put("message_version", secureEcom.getMessageVersion());
                threeDS.put("server_trans_ref", secureEcom.getServerTransactionId());
                threeDS.put("ds_trans_ref", secureEcom.getDirectoryServerTransactionId());
                threeDS.put("value", secureEcom.getAuthenticationValue());

                JsonDoc authentication =
                        new JsonDoc()
                                .set("id", secureEcom.getServerTransactionId())
                                .set("three_ds", threeDS);
                paymentMethod.set("authentication", authentication);
            }

            // Click to Pay post-decrypt flow
            if (!isNullOrEmpty(creditCardData.getDecryptId()) && creditCardData.getMobileType() == MobilePaymentMethodType.CLICK_TO_PAY) {
                var paymentToken = new JsonDoc()
                        .set("dpa_reference", creditCardData.getDpaReference());

                var digitalWallet = new JsonDoc()
                        .set("provider", mapDigitalWalletType(Target.GP_API, creditCardData.getMobileType()))
                        .set("decrypt", new JsonDoc().set("id", creditCardData.getDecryptId()))
                        .set("payment_token", paymentToken);

                paymentMethod.set("digital_wallet", digitalWallet);
                paymentMethod.set("id", creditCardData.getToken());
            }
        }

        if (builderPaymentMethod instanceof EBT) {
            EBT ebt = (EBT) builderPaymentMethod;
            paymentMethod.set("name", ebt.getCardHolderName());
        }

        if (builderPaymentMethod instanceof eCheck) {
            eCheck check = (eCheck) builderPaymentMethod;
            paymentMethod.set("name", check.getCheckHolderName());
            paymentMethod.set("narrative", check.getMerchantNotes());

            JsonDoc bankTransfer =
                    new JsonDoc()
                            .set("account_number", check.getAccountNumber())
                            .set("account_type", (check.getAccountType() != null) ? EnumUtils.getMapping(Target.GP_API, check.getAccountType()) : null)
                            .set("check_reference", check.getCheckReference())
                            .set("sec_code", check.getSecCode());

            JsonDoc bank =
                    new JsonDoc()
                            .set("code", check.getRoutingNumber())
                            .set("name", check.getBankName());

            if (bank.has("code")) {
                String code = bank.getString("code");
                maskedData.putAll(
                        MaskValueUtil.hideValues(
                                new ElementToMask("payment_method.bank_transfer.bank.code", code, 0, code.length() - 4)
                        )
                );
            }
            if (bankTransfer.has("account_number")) {
                String accountNumber = bankTransfer.getString("account_number");
                maskedData.putAll(
                        MaskValueUtil.hideValues(
                                new ElementToMask("payment_method.bank_transfer.account_number", accountNumber, 0, accountNumber.length() - 4)
                        )
                );
            }

            if (check.getBankAddress() != null) {
                Address checkBankAddress = check.getBankAddress();
                JsonDoc address =
                        new JsonDoc()
                                .set("line_1", checkBankAddress.getStreetAddress1())
                                .set("line_2", checkBankAddress.getStreetAddress2())
                                .set("line_3", checkBankAddress.getStreetAddress3())
                                .set("city", checkBankAddress.getCity())
                                .set("postal_code", checkBankAddress.getPostalCode())
                                .set("state", checkBankAddress.getState())
                                .set("country", checkBankAddress.getCountryCode());

                bank.set("address", address);
            }

            bankTransfer.set("bank", bank);

            paymentMethod.set("bank_transfer", bankTransfer);

        }

        if (builderPaymentMethod instanceof AlternativePaymentMethod) {
            var alternatepaymentMethod = (AlternativePaymentMethod) builderPaymentMethod;

            boolean isCashpresso = isCashpressoAlternativePayment(alternatepaymentMethod);
            if (isCashpresso) {
                validateCashpressoRegion(gateway.getGpApiConfig().getCountry());
                if (alternatepaymentMethod.getPaymentPlan() == null) {
                    throw new UnsupportedTransactionException("Cashpresso requires payment_plan.");
                }
                validateCashpressoPayIn3MinimumAmount(alternatepaymentMethod.getPaymentPlan(), builder.getAmount());
                if (builder.getCashpressoShippingMethod() == null) {
                    throw new UnsupportedTransactionException("Cashpresso requires shipping_method.");
                }
                if (StringUtils.isNullOrEmpty(builder.getCashpressoShippingDate())) {
                    throw new UnsupportedTransactionException("Cashpresso requires shipping_date.");
                }
            }

            boolean isBlikLevelZero = isBlikLevelZeroAlternativePayment(alternatepaymentMethod);
            if (alternatepaymentMethod.getMode() == AlternativePaymentMethodMode.LEVEL_ZERO) {
                validateBlikLevelZero(alternatepaymentMethod, builder);
            }

            paymentMethod.set("name", alternatepaymentMethod.getAccountHolderName());
            var apm = new JsonDoc()
                    .set("provider", alternatepaymentMethod.getAlternativePaymentMethodType().getValue())
                    .set("address_override_mode", alternatepaymentMethod.getAddressOverrideMode());

            if (isBlikLevelZero) {
                apm
                        .set("mode", alternatepaymentMethod.getMode() != null ? alternatepaymentMethod.getMode().getValue() : null)
                        .set("payment_code_initiator", alternatepaymentMethod.getPaymentCodeInitiator())
                        .set("payment_code", alternatepaymentMethod.getPaymentCode());
            }

            if (isCashpresso) {
                apm.set("payment_plan", alternatepaymentMethod.getPaymentPlan() != null ? alternatepaymentMethod.getPaymentPlan().name() : null);

                if (builder.getCustomerData() != null) {
                    paymentMethod
                            .set("first_name", builder.getCustomerData().getFirstName())
                            .set("last_name", builder.getCustomerData().getLastName());
                }
            }

            if (alternatepaymentMethod.getAlternativePaymentMethodType().name().equalsIgnoreCase("OB")) {
                    var bank = new JsonDoc()
                            .set("name", alternatepaymentMethod.getBank().getValue());
                    var banktransfer = new JsonDoc()
                            .set("bank", bank);
                    paymentMethod.set("bank_transfer", banktransfer);
            }
            if (alternatepaymentMethod.getAlternativePaymentMethodType() == AlternativePaymentType.ERATY) {
                apm.set("category", "BNPL");

                if (alternatepaymentMethod.getTerms() != null) {
                    var terms = new JsonDoc()
                            .set("time_unit", alternatepaymentMethod.getTerms().getTimeUnit())
                            .set("count", alternatepaymentMethod.getTerms().getCount())
                            .set("mode", alternatepaymentMethod.getTerms().getMode());
                    apm.set("terms", terms);
                }
            }
            paymentMethod.set("apm", apm);
        }

        if (builderPaymentMethod instanceof BankPayment) {
            var bankpaymentMethod = (BankPayment) builderPaymentMethod;


            String[] countriesArray = null;
            if (bankpaymentMethod.getCountries() != null) {
                countriesArray = new String[bankpaymentMethod.getCountries().size()];
                countriesArray = bankpaymentMethod.getCountries().toArray(countriesArray);
            }

            JsonDoc apm =
                    new JsonDoc()
                            .set("provider", PaymentProvider.OPEN_BANKING.toString())
                            .set("countries", countriesArray);

            paymentMethod.set("apm", apm);

            var bankPaymentType = bankpaymentMethod.getBankPaymentType() != null ? bankpaymentMethod.getBankPaymentType() : OpenBankingProvider.getBankPaymentType(builder.getCurrency());

            var bankTransfer =
                    new JsonDoc()
                            .set("account_number", bankPaymentType == BankPaymentType.FASTERPAYMENTS ? bankpaymentMethod.getAccountNumber() : "")
                            .set("iban", bankPaymentType == BankPaymentType.SEPA ? bankpaymentMethod.getIban() : "");

            if (bankTransfer.has("account_number")) {
                String accountNumber = bankTransfer.getString("account_number");
                maskedData.putAll(
                        MaskValueUtil.hideValues(
                                new ElementToMask("payment_method.bank_transfer.account_number", accountNumber, 0, accountNumber.length() - 4)
                        )
                );
            }
            if (bankTransfer.has("iban")) {
                String iban = bankTransfer.getString("iban");
                maskedData.putAll(
                        MaskValueUtil.hideValues(
                                new ElementToMask("payment_method.bank_transfer.iban", iban, 0, iban.length() - 4)
                        )
                );
            }

            var bank =
                    new JsonDoc()
                            .set("code", bankpaymentMethod.getSortCode())
                            .set("name", bankpaymentMethod.getAccountName());

            bankTransfer.set("bank", bank);

            if (builder.getRemittanceReferenceType() != null) {
                var remittance =
                        new JsonDoc()
                                .set("type", builder.getRemittanceReferenceType().toString())
                                .set("value", builder.getRemittanceReferenceValue());

                bankTransfer.set("remittance_reference", remittance);
            }

            paymentMethod.set("bank_transfer", bankTransfer);
        }

        if (builderPaymentMethod instanceof BNPL) {
            BNPL bnpl = (BNPL) builder.getPaymentMethod();

            var bnplType =
                    new JsonDoc()
                            .set("provider", EnumUtils.getMapping(Target.GP_API, bnpl.BNPLType));

            paymentMethod
                    .set("name", builder.getCustomerData() != null ? builder.getCustomerData().getFirstName() + " " + builder.getCustomerData().getLastName() : null)
                    .set("bnpl", bnplType);
        }

        // Encryption
        if (builderPaymentMethod instanceof IEncryptable) {
            IEncryptable encryptable = (IEncryptable) builderPaymentMethod;
            EncryptionData encryptionData = encryptable.getEncryptionData();

            if (encryptionData != null) {
                JsonDoc encryption =
                        new JsonDoc()
                                .set("version", encryptionData.getVersion());

                if (!StringUtils.isNullOrEmpty(encryptionData.getKtb())) {
                    encryption.set("method", "KTB");
                    encryption.set("info", encryptionData.getKtb());
                    encryption.set("type", encryptionData.getType());
                } else if (!StringUtils.isNullOrEmpty(encryptionData.getKsn())) {
                    encryption.set("method", "KSN");
                    encryption.set("info", encryptionData.getKsn());
                    encryption.set("type", encryptionData.getType());
                }

                if (encryption.has("info")) {
                    paymentMethod.set("encryption", encryption);
                }
            }
        }

        if (builderTransactionType == TransactionType.Create && builder.getPayByLinkData() instanceof PayByLinkData) {
            var payByLinkData = builder.getPayByLinkData();

            JsonDoc displayConfiguration = new JsonDoc()
                    .set("iframe_dimensions_domain", payByLinkData.getDisplayConfiguration() != null
                            ? payByLinkData.getDisplayConfiguration().getIframeDimensionsDomain()
                            : null)
                    .set("iframe_response_domain", payByLinkData.getDisplayConfiguration() != null
                            ? payByLinkData.getDisplayConfiguration().getIframeResponseDomain()
                            : null)
                    .set("cardholder_name", payByLinkData.getDisplayConfiguration() != null
                            ? payByLinkData.getDisplayConfiguration().getCardholderName()
                            : null)
                    .set("cvv", payByLinkData.getDisplayConfiguration() != null
                            ? payByLinkData.getDisplayConfiguration().getCvv()
                            : null);

            var requestData =
                    new JsonDoc()
                            .set("account_name", gateway.getGpApiConfig().getAccessTokenInfo().getTransactionProcessingAccountName())
                            .set("account_id", gateway.getGpApiConfig().getAccessTokenInfo().getTransactionProcessingAccountID())
                            .set("type", payByLinkData.getType().toString())
                            .set("usage_mode", payByLinkData.getUsageMode() != null ? payByLinkData.getUsageMode().getValue() : null)
                            .set("usage_limit", payByLinkData.getUsageLimit() != null ? payByLinkData.getUsageLimit() : null)
                            .set("reference", builder.getClientTransactionId() != null ? builder.getClientTransactionId() : java.util.UUID.randomUUID().toString())
                            .set("name", payByLinkData.getName() != null ? payByLinkData.getName() : null)
                            .set("description", builder.getDescription() != null ? builder.getDescription() : null)
                            .set("shippable", payByLinkData.isShippable() == Boolean.TRUE ? "YES" : "NO")
                            .set("shipping_amount", StringUtils.toNumeric(payByLinkData.getShippingAmount()))
                            .set("expiration_date", payByLinkData.getExpirationDate() != null ? getDateIfNotNull(payByLinkData.getExpirationDate()) : null)
                            // .set("status", payByLinkData.getStatus() != null ? payByLinkData.getStatus().toString() : null)
                            .set("status", PayByLinkStatus.ACTIVE.toString())
                            .set("images", payByLinkData.getImages() != null ? payByLinkData.getImages().toString() : null)
                            .set("submit_button_label", payByLinkData.getSubmitButtonLabel())
                            .set("display_configuration", displayConfiguration.isEmpty() ? null : displayConfiguration);

            if (!payByLinkData.getType().equals(PayByLinkType.HOSTED_PAYMENT_PAGE)) {

                var transactions =
                        new JsonDoc()
                                .set("amount", StringUtils.toNumeric(builder.getAmount()))
                                .set("channel", gateway.getGpApiConfig().getChannel())
                                .set("currency", builder.getCurrency())
                                .set("country", gateway.getGpApiConfig().getCountry())
                                .set("allowed_payment_methods", payByLinkData.getAllowedPaymentMethods());
                requestData.set("transactions", transactions);
            }

            var notifications =
                    new JsonDoc()
                            .set("cancel_url", payByLinkData.getCancelUrl())
                            .set("return_url", payByLinkData.getReturnUrl())
                            .set("status_url", payByLinkData.getStatusUpdateUrl());

            if (payByLinkData.getType().equals(PayByLinkType.HOSTED_PAYMENT_PAGE)) {
                if (isCashpressoEnabledForPayByLink(payByLinkData)) {
                    validateCashpressoRegion(gateway.getGpApiConfig().getCountry());
                }

                var transactionConfiguration =
                        new JsonDoc()
                                .set("channel", gateway.getGpApiConfig().getChannel())
                                .set("country", gateway.getGpApiConfig().getCountry())
                                .set("currency", builder.getCurrency())
                                .set("currency_conversion_mode", payByLinkData.getIsDccEnabled() ? "YES" : "NO")
                                .set("capture_mode", getCaptureMode(builder))
                                .set("allowed_payment_methods", payByLinkData.getAllowedPaymentMethods());

                var authentication = new JsonDoc()
                        .set("preference", payByLinkData.getPaymentMethodConfiguration().getChallengeRequestIndicator())
                        .set("exempt_status", payByLinkData.getPaymentMethodConfiguration().getExemptStatus())
                        .set("billing_address_required", payByLinkData.getPaymentMethodConfiguration().getIsBillingAddressRequired() ? "YES" : "NO");

                var apm = new JsonDoc()
                        .set("shipping_address_enabled", payByLinkData.getPaymentMethodConfiguration().getIsShippableAddressEnabled() ? "YES" : "NO")
                        .set("address_override", payByLinkData.getPaymentMethodConfiguration().getIsAddressOverrideAllowed() ? "YES" : "NO");

                var cashpressoPlans = payByLinkData.getPaymentMethodConfiguration().getCashpressoPaymentPlans();
                if (cashpressoPlans != null && cashpressoPlans.length > 0) {
                    validateCashpressoPayIn3MinimumAmount(cashpressoPlans, builder.getAmount());
                    var configurations = new ArrayList<HashMap<String, Object>>();
                    var configuration = new HashMap<String, Object>();
                    configuration.put("provider", AlternativePaymentType.CASHPRESSO.name());
                    configuration.put("payment_plans", mapCashpressoPaymentPlans(cashpressoPlans));
                    configurations.add(configuration);
                    apm.set("configurations", configurations);
                }

                var paymentMethodConfiguration =
                        new JsonDoc()
                                .set("authentication", authentication)
                                .set("apm", apm)
                                .set("storage_mode", payByLinkData.getPaymentMethodConfiguration().getStorageMode())
                                .set("entry_mode", payByLinkData.getEntryMode() != null ? payByLinkData.getEntryMode().getValue() : null);

                var digitalWalletProviders = payByLinkData.getPaymentMethodConfiguration().getDigitalWalletProviders();
                if (digitalWalletProviders != null && digitalWalletProviders.length > 0) {
                    paymentMethodConfiguration.set("digital_wallets", new JsonDoc().set("provider", digitalWalletProviders));
                }

                var shippingAddress = GetBasicAddressInformation(builder.getShippingAddress(), true);

                var shippingPhone = setPhoneInformation(builder.getShippingPhone());

                var surcharges = new ArrayList<HashMap<String, Object>>();
                if (payByLinkData.getSurcharge() != null) {
                    for (var surcharge : payByLinkData.getSurcharge()) {
                        if (surcharge == null) {
                            continue;
                        }

                        var surchargeData = new HashMap<String, Object>();
                        surchargeData.put("amount", StringUtils.toNumeric(surcharge.getAmount()));
                        surchargeData.put("card_type", surcharge.getCardType() != null ? surcharge.getCardType() : null);
                        surcharges.add(surchargeData);
                    }
                }

                JsonDoc order =
                        new JsonDoc()
                                .set("amount", StringUtils.toNumeric(builder.getAmount()))
                                .set("currency", builder.getCurrency())
                                .set("reference", builder.getClientTransactionId() != null ? builder.getClientTransactionId() : java.util.UUID.randomUUID().toString())
                                .set("transaction_configuration", transactionConfiguration)
                                .set("payment_method_configuration", paymentMethodConfiguration)
                                .set("shipping_address", shippingAddress)
                                .set("shipping_phone", shippingPhone)
                                .set("surcharge", surcharges.isEmpty() ? null : surcharges)
                                .set("tax_amount", StringUtils.toNumeric(builder.getOrderDetails() != null ? builder.getOrderDetails().getTaxAmount() : null))
                                .set("shipping_amount", StringUtils.toNumeric(builder.getShippingAmount()))
                                .set("shipping_method", builder.getBNPLShippingMethod() != null ? builder.getBNPLShippingMethod().toString() : 
                                     (isCashpressoEnabledForPayByLink(payByLinkData) && builder.getCashpressoShippingMethod() != null ? 
                                      builder.getCashpressoShippingMethod().name() : null))
                                .set("shipping_date", isCashpressoEnabledForPayByLink(payByLinkData) ? builder.getCashpressoShippingDate() : null);
                
                // Add items if present
                if (builder.getMiscProductData() != null && builder.getMiscProductData().size() > 0) {
                    if (isCashpressoEnabledForPayByLink(payByLinkData)) {
                        setItemDetailsListForCashpresso(builder, order);
                    } else if (builder.getPaymentMethod() instanceof BNPL) {
                        setItemDetailsListForBNPL(builder, order);
                    } else {
                        setItemDetailsListForApm(builder, order);
                    }
                }
                
                requestData.set("order", order);

                // Visa installments configuration for HPP
                if (builder.getPayByLinkData() != null && builder.getPayByLinkData().getInstallmentData() != null) {
                    InstallmentData installments = builder.getPayByLinkData().getInstallmentData();
                    JsonDoc installmentsData = new JsonDoc();

                    if (installments.getFundingMode() != null && !installments.getFundingMode().isEmpty()) {
                        installmentsData.set("funding_mode", installments.getFundingMode());
                    }

                    if (installments.getTerms() != null) {
                        JsonDoc terms = new JsonDoc()
                                .set("max_time_unit_number", installments.getTerms().getMaxTimeUnitNumber() != null ? installments.getTerms().getMaxTimeUnitNumber() : null)
                                .set("max_amount", installments.getTerms().getMaxAmount() != null ? installments.getTerms().getMaxAmount() : null);
                        installmentsData.set("terms", terms);
                    }

                    requestData.set("installments", installmentsData);
                }

                var payer = setPayerInformation(builder);
                requestData.set("payer", payer);
            }

            requestData.set("notifications", notifications);

            return (GpApiRequest)
                    new GpApiRequest()
                            .setVerb(GpApiRequest.HttpMethod.Post)
                            .setEndpoint(merchantUrl + GpApiRequest.PAYBYLINK_ENDPOINT)
                            .setRequestBody(requestData.toString())
                            .setMaskedData(maskedData);

        }

        if (builder.getTransactionType() == TransactionType.TransferFunds) {
            if (!(builder.getPaymentMethod() instanceof AccountFunds)) {
                throw new UnsupportedTransactionException("Payment method doesn't support funds transfers");
            }

            var fundsData = (AccountFunds) builder.getPaymentMethod();

            var payload =
                    new JsonDoc()
                            .set("account_id", fundsData.getAccountId())
                            .set("account_name", fundsData.getAccountName())
                            .set("recipient_account_id", fundsData.getRecipientAccountId())
                            .set("reference", builder.getClientTransactionId() != null ? builder.getClientTransactionId() : GenerationUtils.generateOrderId())
                            .set("amount", toNumeric(builder.getAmount()))
                            .set("description", builder.getDescription())
                            .set("usable_balance_mode", fundsData.getUsableBalanceMode() == null
                                    ? null
                                    : fundsData.getUsableBalanceMode().toString());

            String endpoint = merchantUrl;
            if (!StringUtils.isNullOrEmpty(fundsData.getMerchantId())) {
                endpoint = GpApiRequest.getMerchantUrl(gateway.getGpApiConfig(), fundsData.getMerchantId());
            }

            return (GpApiRequest)
                    new GpApiRequest()
                            .setVerb(GpApiRequest.HttpMethod.Post)
                            .setEndpoint(endpoint + GpApiRequest.TRANSFER_ENDPOINT)
                            .setRequestBody(payload.toString())
                            .setMaskedData(maskedData);
        }

        if (builderTransactionType == TransactionType.Decrypt) {
            if (!(builderPaymentMethod instanceof CreditCardData)) {
                throw new UnsupportedTransactionException("Decrypt is only supported with CreditCardData containing a Click to Pay token.");
            }
            CreditCardData ctpCard = (CreditCardData) builderPaymentMethod;

            var paymentToken = new JsonDoc()
                    .set("data", ctpCard.getToken());
            if (!isNullOrEmpty(ctpCard.getDpaReference())) {
                paymentToken.set("dpa_reference", ctpCard.getDpaReference());
            }
            var digitalWallet = new JsonDoc()
                    .set("provider", mapDigitalWalletType(Target.GP_API, ctpCard.getMobileType()))
                    .set("brand", ctpCard.getCardType())
                    .set("payment_token", paymentToken);

            if (!isNullOrEmpty(builder.getDynamicDescriptor())) {
                paymentMethod.set("narrative", builder.getDynamicDescriptor());
            }
            paymentMethod.set("digital_wallet", digitalWallet);

            var decryptData = new JsonDoc()
                    .set("account_name", gateway.getGpApiConfig().getAccessTokenInfo().getTransactionProcessingAccountName())
                    .set("account_id", gateway.getGpApiConfig().getAccessTokenInfo().getTransactionProcessingAccountID())
                    .set("type", "DECRYPT")
                    .set("channel", gateway.getGpApiConfig().getChannel())
                    .set("country", gateway.getGpApiConfig().getCountry())
                    .set("currency", builder.getCurrency())
                    .set("payment_method", paymentMethod);

            return (GpApiRequest)
                    new GpApiRequest()
                            .setVerb(GpApiRequest.HttpMethod.Post)
                            .setEndpoint(merchantUrl + GpApiRequest.DECRYPT_ENDPOINT)
                            .setRequestBody(decryptData.toString())
                            .setMaskedData(maskedData);
        }

        JsonDoc data = new JsonDoc()
                .set("account_name", gateway.getGpApiConfig().getAccessTokenInfo().getTransactionProcessingAccountName())
                .set("account_id", gateway.getGpApiConfig().getAccessTokenInfo().getTransactionProcessingAccountID())
                .set("type", builderTransactionType == Refund ? "REFUND" : "SALE") // [SALE, REFUND]
                .set("channel", gateway.getGpApiConfig().getChannel()) // [CP, CNP]
                .set("capture_mode", getCaptureMode(builder)) // [AUTO, LATER, MULTIPLE]
                //.set("remaining_capture_count", "") // Pending Russell
                .set("authorization_mode", builder.isAllowPartialAuth() ? "PARTIAL" : null)
                .set("amount", StringUtils.toNumericWithCurrency(builder.getAmount(),builder.getCurrency()))
                .set("currency", builder.getCurrency())
                .set("reference", isNullOrEmpty(builder.getClientTransactionId()) ? java.util.UUID.randomUUID().toString() : builder.getClientTransactionId())
                .set("description", builder.getDescription())
                //.set("order_reference", builder.getOrderId())
                .set("gratuity_amount", StringUtils.toNumericWithCurrency(builder.getGratuity(),builder.getCurrency()))
                .set("cashback_amount", StringUtils.toNumericWithCurrency(builder.getCashBackAmount(),builder.getCurrency()))
                .set("surcharge_amount", StringUtils.toNumericWithCurrency(builder.getSurchargeAmount(),builder.getCurrency()))
                .set("convenience_amount", StringUtils.toNumericWithCurrency(builder.getConvenienceAmount(),builder.getCurrency()))
                .set("country", gateway.getGpApiConfig().getCountry())
                //.set("language", language)
                .set("ip_address", builder.getCustomerIpAddress())
                //.set("site_reference", "")
                .set("merchant_category", builder.getMerchantCategory() != null ? builder.getMerchantCategory().toString() : null)
                .set("currency_conversion", builder.getDccRateData() != null ? getDccId(builder.getDccRateData()) : null)
                .set("payment_method", paymentMethod)
                .set("risk_assessment", builder.getFraudFilterMode() != null ? mapFraudManagement(builder) : null)
                .set("link", !StringUtils.isNullOrEmpty(builder.getPaymentLinkId()) ?
                        new JsonDoc().set("id", builder.getPaymentLinkId()) : null);

        if (builder.getCommercialData() != null) {
            var commercialData = builder.getCommercialData();
            data.set("tax_amount", StringUtils.toNumeric(commercialData.getTaxAmount()))
                    .set("tax_mode", commercialData.getTaxType().getValue())
                    .set("purchase_order_number", commercialData.getPoNumber());

            var payerDetails = builder.getPayerDetails();
            JsonDoc payer = new JsonDoc()
                    .set("tax_id_reference", payerDetails.getTaxIdReference())
                    .set("name", payerDetails.getName())
                    .set("email", payerDetails.getEmail())
                    .set("country", payerDetails.getCountry())
                    .set("landline_phone", payerDetails.getLandlinePhone())
                    .set("mobile_phone", payerDetails.getMobilePhone());

            var billingAddressDetails = payerDetails.getBillingAddress();
            JsonDoc billingAddress = new JsonDoc()
                    .set("line_1", billingAddressDetails.getStreetAddress1())
                    .set("line_2", billingAddressDetails.getStreetAddress2())
                    .set("city", billingAddressDetails.getCity())
                    .set("state", billingAddressDetails.getState())
                    .set("postal_code", billingAddressDetails.getPostalCode())
                    .set("country", billingAddressDetails.getCountry());

            payer.set("billing_address", billingAddress);
            if (!payer.getKeys().isEmpty()) {
                data.set("payer", payer);
            }

            var orderDetails = builder.getOrderDetails();
            if (orderDetails != null) {
                JsonDoc order = new JsonDoc()
                        .set("taxes", orderDetails.getTaxes())
                        .set("local_tax_percentage", orderDetails.getLocalTaxPercentage())
                        .set("buyer_recipient_name", orderDetails.getBuyerRecipientName())
                        .set("state_tax_id_reference", orderDetails.getStateTaxIdReference())
                        .set("merchant_tax_id_reference", orderDetails.getMerchantTaxIdReference());
                if (!order.getKeys().isEmpty()) {
                    data.set("order", order);
                }
            }
        }


        if (builderPaymentMethod instanceof CreditCardData && builder.getMaskedDataResponse() != null && (((CreditCardData) builderPaymentMethod).getMobileType() == MobilePaymentMethodType.CLICK_TO_PAY)) {
            data.set("masked", builder.getMaskedDataResponse() ? "YES" : "NO");
        }

        if (builderPaymentMethod instanceof eCheck || builderPaymentMethod instanceof AlternativePaymentMethod || builderPaymentMethod instanceof BNPL) {
            JsonDoc payer = setPayerInformation(builder);
            if (!payer.getKeys().isEmpty()) {
                data.set("payer", payer);
            }
        }

        // Set Order Reference
        if (!StringUtils.isNullOrEmpty(builder.getOrderId())) {
            JsonDoc order =
                    new JsonDoc()
                            .set("reference", builder.getOrderId());

            data.set("order", order);
        }

        if (builderPaymentMethod instanceof AlternativePaymentMethod || builderPaymentMethod instanceof BNPL || builderPaymentMethod instanceof CreditCardData) {
            setOrderInformation(builder, data);
        }

        if (builderPaymentMethod instanceof AlternativePaymentMethod ||
                builderPaymentMethod instanceof BNPL ||
                builderPaymentMethod instanceof BankPayment) {
            data.set("notifications", setNotificationUrls(builder));
        }

        if (builder.getInstallmentData() != null &&
                builder.getInstallmentData().getProgram() != null &&
                builder.getInstallmentData().getProgram().equals("VIS")) {
            data.set("installment", setVisaInstallmentData(builder.getInstallmentData()));
        }

        // Stored Credential
        if (builder.getStoredCredential() != null) {
            data.set("initiator", EnumUtils.getMapping(Target.GP_API, builder.getStoredCredential().getInitiator()));
            JsonDoc storedCredential =
                    new JsonDoc()
                            .set("model", EnumUtils.getMapping(Target.GP_API, builder.getStoredCredential().getType()))
                            .set("reason", EnumUtils.getMapping(Target.GP_API, builder.getStoredCredential().getReason()))
                            .set("sequence", EnumUtils.getMapping(Target.GP_API, builder.getStoredCredential().getSequence()))
                            .set("contract_reference", builder.getStoredCredential().getContractReference());
            data.set("stored_credential", storedCredential);

            //set installment data
            if(builder.getInstallmentData() != null && builder.getStoredCredential().getType().equals(StoredCredentialType.Installment)) {
                data.set("installment", setInstallmentData(builder.getInstallmentData()));
            }
        }

        return (GpApiRequest)
                new GpApiRequest()
                        .setVerb(GpApiRequest.HttpMethod.Post)
                        .setEndpoint(merchantUrl + GpApiRequest.TRANSACTION_ENDPOINT)
                        .setRequestBody(data.toString())
                        .setMaskedData(maskedData);
    }

    private static JsonDoc setPhoneInformation(PhoneNumber phoneNumber) {
        return new JsonDoc()
                .set("subscriber_number", phoneNumber.getNumber())
                .set("country_code", phoneNumber.getCountryCode());
    }

    private static JsonDoc setNotificationUrls(AuthorizationBuilder builder) {
        INotificationData payment = null;
        IPaymentMethod builderPaymentMethod = builder.getPaymentMethod();

        if (builderPaymentMethod instanceof AlternativePaymentMethod) {
            payment = (AlternativePaymentMethod) builderPaymentMethod;
        }

        if (builderPaymentMethod instanceof BNPL) {
            payment = (BNPL) builderPaymentMethod;
        }

        if (builderPaymentMethod instanceof BankPayment) {
            payment = (BankPayment) builderPaymentMethod;
        }

        var notifications = new JsonDoc();

        if (payment != null) {
            notifications
                    .set("return_url", payment.getReturnUrl())
                    .set("status_url", payment.getStatusUpdateUrl())
                    .set("cancel_url", payment.getCancelUrl());
        }

        return notifications;
    }

    private static JsonDoc setPayerInformation(AuthorizationBuilder builder) {
        JsonDoc payer = new JsonDoc();
        String payerId = builder.getCustomerId() != null ? builder.getCustomerId() : (builder.getCustomerData() != null ? builder.getCustomerData().getId() : null);
        payer.set("id", payerId);
        String payerReference = builder.getCustomerData() != null ? builder.getCustomerData().getKey() : null;
        payer.set("reference", payerReference);

        if (builder.getPaymentMethod() instanceof eCheck) {
            JsonDoc billingAddress = GetBasicAddressInformation(builder.getBillingAddress(), false);

            if (!billingAddress.getKeys().isEmpty()) {
                payer.set("billing_address", billingAddress);
            }

            if (builder.getCustomerData() != null) {
                payer.set("name", builder.getCustomerData().getFirstName() + " " + builder.getCustomerData().getLastName());
                payer.set("date_of_birth", builder.getCustomerData().getDateOfBirth());
            }

            payer.set("landline_phone", StringUtils.toNumeric(builder.getCustomerData().getHomePhone()) != null ? StringUtils.toNumeric(builder.getCustomerData().getHomePhone()) : builder.getHomePhone().toString());
            payer.set("mobile_phone", StringUtils.toNumeric(builder.getCustomerData().getMobilePhone()) != null ? StringUtils.toNumeric(builder.getCustomerData().getMobilePhone()) : builder.getMobilePhone().toString());
        } else if (builder.getPaymentMethod() instanceof AlternativePaymentMethod) {
            var alternativePaymentMethodPayer = (AlternativePaymentMethod) builder.getPaymentMethod();

            if (alternativePaymentMethodPayer.getAlternativePaymentMethodType() == AlternativePaymentType.ERATY) {
                payer.set("email", builder.getCustomerData() != null ? builder.getCustomerData().getEmail() : null);
                payer.set("country", alternativePaymentMethodPayer.getCountry());
            }

            if (isBlikLevelZeroAlternativePayment(alternativePaymentMethodPayer)) {
                Customer customerData = builder.getCustomerData();

                if (customerData != null) {
                    payer
                            .set("first_name", customerData.getFirstName())
                            .set("last_name", customerData.getLastName())
                            .set("email", customerData.getEmail())
                            .set("ip_address", customerData.getIpAddress())
                            .set("user_agent", customerData.getUserAgent());
                }
            }

            if (isCashpressoAlternativePayment(alternativePaymentMethodPayer)) {
                payer.set("email", builder.getCustomerData() != null ? builder.getCustomerData().getEmail() : null);

                JsonDoc billingAddress = GetBasicAddressInformation(builder.getBillingAddress(), false);
                if (!billingAddress.getKeys().isEmpty()) {
                    payer.set("billing_address", billingAddress);
                }

                if (builder.getHomePhone() == null && builder.getCustomerData() != null && builder.getCustomerData().getPhone() != null) {
                    JsonDoc homePhone = new JsonDoc()
                            .set("country_code", builder.getCustomerData().getPhone().getCountryCode())
                            .set("subscriber_number", builder.getCustomerData().getPhone().getNumber());
                    payer.set("home_phone", homePhone);
                }
            }


            if (builder.getHomePhone() != null) {
                JsonDoc homePhone =
                        new JsonDoc()
                                .set("country_code", builder.getHomePhone().getCountryCode())
                                .set("subscriber_number", builder.getHomePhone().getNumber());

                if (!homePhone.getKeys().isEmpty()) {
                    payer.set("home_phone", homePhone);
                }
            }

            if (builder.getWorkPhone() != null) {
                var workPhone =
                        new JsonDoc()
                                .set("country_code", builder.getWorkPhone().getCountryCode())
                                .set("subscriber_number", builder.getWorkPhone().getNumber());

                if (!workPhone.getKeys().isEmpty()) {
                    payer.set("work_phone", workPhone);
                }
            }
        } else if (builder.getPaymentMethod() instanceof BNPL && builder.getCustomerData() != null) {
            payer
                    .set("email", builder.getCustomerData().getEmail())
                    .set("date_of_birth", builder.getCustomerData().getDateOfBirth());

            JsonDoc billing_address = GetBasicAddressInformation(builder.getBillingAddress(), false);

            if (builder.getCustomerData() != null) {
                billing_address
                        .set("first_name", builder.getCustomerData().getFirstName() != null ? builder.getCustomerData().getFirstName() : "")
                        .set("last_name", builder.getCustomerData().getLastName() != null ? builder.getCustomerData().getLastName() : "");

                payer.set("billing_address", billing_address);

                if (builder.getCustomerData().getPhone() != null) {
                    JsonDoc homePhone = new JsonDoc();

                    homePhone
                            .set("country_code", builder.getCustomerData().getPhone().getCountryCode())
                            .set("subscriber_number", builder.getCustomerData().getPhone().getNumber());

                    payer.set("contact_phone", homePhone);

                }

                if (builder.getCustomerData().getDocuments() != null) {

                    var documents = new ArrayList<HashMap<String, Object>>();
                    for (var document : builder.getCustomerData().getDocuments()) {
                        var doc = new HashMap<String, Object>();

                        doc.put("type", document.getType().toString());
                        doc.put("reference", document.getReference());
                        doc.put("issuer", document.getIssuer());

                        documents.add(doc);
                    }

                    payer.set("documents", documents);
                }
            }
        } else if (builder.getPayByLinkData() != null && builder.getPayByLinkData().getType() == PayByLinkType.HOSTED_PAYMENT_PAGE) {

            var billingAddress = GetBasicAddressInformation(builder.getBillingAddress(), true);
            if (builder.getCustomerData().getPhone() != null) {
                JsonDoc mobilePhone = setPhoneInformation(builder.getCustomerData().getPhone());
                payer.set("mobile_phone", mobilePhone);
            }
            payer
                    .set("status", builder.getCustomer().getStatus())
                    .set("name", builder.getCustomer().getFirstName() + " " + builder.getCustomer().getLastName())
                    .set("first_name", builder.getCustomer().getFirstName())
                    .set("last_name", builder.getCustomer().getLastName())
                    .set("language", builder.getCustomer().getLanguage())
                    .set("email", builder.getCustomer().getEmail())
                    .set("address_match_indicator", builder.getCustomer().getIsShippingAddressSameAsBilling() ? "YES" : "NO")
                    .set("billing_address", billingAddress);
        }

        return payer;
    }

    public static ArrayList<HashMap<String, Object>> mapFraudManagement(AuthorizationBuilder builder) {
        ArrayList<HashMap<String, Object>> rules = new ArrayList<>();
        if (builder.getFraudRules() != null) {
            for (var fraudRule : builder.getFraudRules().getRules()) {
                HashMap<String, Object> rule = new HashMap<>();
                rule.put("reference", fraudRule.getKey());
                rule.put("mode", fraudRule.getMode().getValue());
                rules.add(rule);
            }
        }

        ArrayList<HashMap<String, Object>> result = new ArrayList<>();
        HashMap<String, Object> item = new HashMap<>();
        item.put("mode", builder.getFraudFilterMode().getValue());

        if (rules.size() > 0) {
            item.put("rules", rules);
        }

        result.add(item);

        return result;
    }

    private static String getEntryMode(AuthorizationBuilder builder, String channel) {
        IPaymentMethod builderPaymentMethod = builder.getPaymentMethod();

        if (channel.equals(Channel.CardPresent.getValue())) {
            if (builderPaymentMethod instanceof ITrackData) {
                ITrackData paymentMethod = (ITrackData) builderPaymentMethod;
                if (!StringUtils.isNullOrEmpty(builder.getTagData())) {
                    if (paymentMethod.getEntryMethod() == EntryMethod.Proximity) {
                        return "CONTACTLESS_CHIP";
                    }
                    var emvData = EmvUtils.parseTagData(builder.getTagData());
                    if (emvData.isContactlessMsd()) {
                        return "CONTACTLESS_SWIPE";
                    }
                    return "CHIP";
                }
                if (paymentMethod.getEntryMethod() == EntryMethod.Swipe) {
                    return "SWIPE";
                }
            }
            if (builderPaymentMethod instanceof ICardData && ((ICardData) builderPaymentMethod).isCardPresent()) {
                return "MANUAL";
            }
            return "SWIPE";
        } else {
            if (builderPaymentMethod instanceof ICardData) {
                ICardData paymentMethod = (ICardData) builderPaymentMethod;

                if (paymentMethod.isReaderPresent()) {
                    return "ECOM";
                } else {
                    if (paymentMethod.getEntryMethod() != null) {
                        switch (paymentMethod.getEntryMethod()) {
                            case Phone:
                                return "PHONE";
                            case Moto:
                                return "MOTO";
                            case Mail:
                                return "MAIL";
                            default:
                                break;
                        }
                    }
                }

                if (builder.getTransactionModifier() == TransactionModifier.EncryptedMobile &&
                        builderPaymentMethod instanceof CreditCardData &&
                        ((CreditCardData) builder.getPaymentMethod()).hasInAppPaymentData()
                ) {
                    if (((CreditCardData) builder.getPaymentMethod()).getDecryptId() != null) {
                        return "ECOM";
                    }
                    return "IN_APP";
                }
            }

            return "ECOM";
        }
    }

    private static JsonDoc GetBasicAddressInformation(Address address, boolean isHppPayByLink) {

        JsonDoc basicAddressInformation = new JsonDoc();

        if (address != null) {
            basicAddressInformation
                    .set("line_1", address.getStreetAddress1())
                    .set("line_2", address.getStreetAddress2())
                    .set("line_3", address.getStreetAddress3())
                    .set("city", address.getCity())
                    .set("postal_code", address.getPostalCode())
                    .set("state", address.getState())
                    .set("country", isHppPayByLink ? address.getCountry() : address.getCountryCode());
        }

        return basicAddressInformation;
    }

    private static String getCaptureMode(AuthorizationBuilder builder) {
        if (builder.isMultiCapture()) {
            return "MULTIPLE";
        } else if (builder.getTransactionType() == TransactionType.Auth) {
            return "LATER";
        }
        return "AUTO";
    }

    private static JsonDoc setItemDetailsListForBNPL(AuthorizationBuilder builder, JsonDoc order) {
        var items = new ArrayList<HashMap<String, Object>>();
        for (var product : builder.getMiscProductData()) {
            var item = new HashMap<String, Object>();
            Integer qta = product.getQuantity() != null ? product.getQuantity() : 0;
            BigDecimal taxAmount = product.getTaxAmount() != null ? product.getTaxAmount() : new BigDecimal(0);
            BigDecimal unitAmount = product.getUnitPrice() != null ? product.getUnitPrice() : new BigDecimal(0);
            BigDecimal netUnitAmount = product.getNetUnitAmount() != null ? product.getNetUnitAmount() : new BigDecimal(0);
            BigDecimal discountAmount = product.getDiscountAmount() != null ? product.getDiscountAmount() : new BigDecimal(0);

            item.put("reference", product.getProductId() != null ? product.getProductId() : null);
            item.put("label", product.getProductName() != null ? product.getProductName() : null);
            item.put("description", product.getDescription() != null ? product.getDescription() : null);
            item.put("quantity", qta.toString());
            item.put("unit_amount", StringUtils.toNumeric(unitAmount));
            item.put("total_amount", StringUtils.toNumeric(unitAmount.multiply(new BigDecimal(qta))));
            item.put("tax_amount", StringUtils.toNumeric(taxAmount));
            item.put("discount_amount", discountAmount != null && !discountAmount.toString().equals("0") ? StringUtils.toNumeric(discountAmount) : "0");
            item.put("tax_percentage", product.getTaxPercentage() != null && !product.getTaxPercentage().toString().equals("0") ? StringUtils.toNumeric(product.getTaxPercentage()) : "0");
            item.put("net_unit_amount", StringUtils.toNumeric(netUnitAmount));
            item.put("gift_card_currency", product.getGiftCardCurrency());
            item.put("url", product.getUrl());
            item.put("image_url", product.getImageUrl());

            items.add(item);
        }

        return order.set("items", items);
    }

    private static JsonDoc setItemDetailsListForApm(AuthorizationBuilder builder, JsonDoc order) {
        BigDecimal taxTotalAmount = new BigDecimal(0);
        BigDecimal itemsAmount = new BigDecimal(0);
        BigDecimal orderAmount = new BigDecimal(0);

        if (builder.getMiscProductData() != null) {
            var items = new ArrayList<HashMap<String, Object>>();
            for (var product : builder.getMiscProductData()) {
                Integer qta = product.getQuantity() != null ? product.getQuantity() : 0;
                BigDecimal taxAmount = product.getTaxAmount() != null ? product.getTaxAmount() : new BigDecimal(0);
                BigDecimal unitAmount = product.getUnitPrice() != null ? product.getUnitPrice() : new BigDecimal(0);

                var item = new HashMap<String, Object>();

                item.put("reference", product.getProductId());
                item.put("label", product.getProductName());
                item.put("description", product.getDescription());
                item.put("quantity", qta);
                item.put("unit_amount", StringUtils.toNumeric(unitAmount));
                item.put("unit_currency", product.getUnitCurrency());
                item.put("tax_amount", StringUtils.toNumeric(taxAmount));
                item.put("amount", StringUtils.toNumeric(unitAmount.multiply(new BigDecimal(qta))));

                items.add(item);

                taxTotalAmount = taxTotalAmount.add(taxAmount);
                itemsAmount = itemsAmount.add(unitAmount);
            }

            order.set("tax_amount", StringUtils.toNumeric(taxTotalAmount));
            order.set("item_amount", StringUtils.toNumeric(itemsAmount));

            BigDecimal shippingAmount = builder.getShippingAmount() != null ? builder.getShippingAmount() : new BigDecimal(0);

            order.set("shipping_amount", StringUtils.toNumeric(builder.getShippingAmount()));
            order.set("insurance_offered", builder.getOrderDetails() != null ? (builder.getOrderDetails().hasInsurance() ? "YES" : "NO") : null);
            order.set("shipping_discount", StringUtils.toNumeric(builder.getShippingDiscount()));
            order.set("insurance_amount", StringUtils.toNumeric(builder.getOrderDetails().getInsuranceAmount()));
            order.set("handling_amount", StringUtils.toNumeric(builder.getOrderDetails().getHandlingAmount()));
            BigDecimal insuranceAmount = builder.getOrderDetails().getInsuranceAmount() != null ? builder.getOrderDetails().getInsuranceAmount() : new BigDecimal(0);
            BigDecimal handlingAmount = builder.getOrderDetails().getHandlingAmount() != null ? builder.getOrderDetails().getHandlingAmount() : new BigDecimal(0);

            orderAmount = itemsAmount.add(taxTotalAmount).add(handlingAmount).add(insuranceAmount).add(shippingAmount);

            order.set("amount", StringUtils.toNumeric(orderAmount));
            order.set("currency", builder.getCurrency());
            order.set("items", items);
        }

        return order;
    }

    private static JsonDoc setOrderInformation(AuthorizationBuilder builder, JsonDoc requestBody) {

        JsonDoc order;
        if (requestBody.has("order")) {
            order = requestBody.get("order");
        } else {
            order = new JsonDoc();
        }

        if (builder.getOrderDetails() != null) {
            order.set("description", builder.getOrderDetails().getDescription());
        }

        JsonDoc shippingAddress = new JsonDoc();

        if (builder.getShippingAddress() != null) {
            shippingAddress
                    .set("line_1", builder.getShippingAddress().getStreetAddress1())
                    .set("line_2", builder.getShippingAddress().getStreetAddress2())
                    .set("line_3", builder.getShippingAddress().getStreetAddress3())
                    .set("city", builder.getShippingAddress().getCity())
                    .set("postal_code", builder.getShippingAddress().getPostalCode())
                    .set("state", builder.getShippingAddress().getProvince())
                    .set("country", builder.getShippingAddress().getCountryCode());

            if (!shippingAddress.getKeys().isEmpty()) {
                order.set("shipping_address", shippingAddress);
            }
        }

        if (builder.getShippingPhone() != null) {
            var shippingPhone =
                    new JsonDoc()
                            .set("country_code", builder.getShippingPhone().getCountryCode())
                            .set("subscriber_number", builder.getShippingPhone().getNumber());

            order.set("shipping_phone", shippingPhone);
        }

        //AlternativePaymentMethod
        if (builder.getPaymentMethod() instanceof AlternativePaymentMethod) {
            var apm = (AlternativePaymentMethod) builder.getPaymentMethod();
            if (isCashpressoAlternativePayment(apm)) {
                if (builder.getMiscProductData() != null) {
                    setItemDetailsListForCashpresso(builder, order);
                }
                order.set("shipping_method", builder.getCashpressoShippingMethod() != null ? builder.getCashpressoShippingMethod().name() : null);
                order.set("shipping_date", builder.getCashpressoShippingDate());
            } else if (builder.getMiscProductData() != null) {
                setItemDetailsListForApm(builder, order);
            }
        }

        //Buy Now Pay Later
        if (builder.getPaymentMethod() instanceof BNPL) {
            order
                    .set("shipping_method", builder.getBNPLShippingMethod() != null ? builder.getBNPLShippingMethod().toString() : null);

            if (builder.getMiscProductData() != null) {
                setItemDetailsListForBNPL(builder, order);
            }

            if (builder.getCustomerData() != null) {
                shippingAddress
                        .set("first_name", builder.getCustomerData().getFirstName())
                        .set("last_name", builder.getCustomerData().getLastName());
            }
        }

        if (!shippingAddress.getKeys().isEmpty()) {
            order.set("shipping_address", shippingAddress);
        }

        //set supplementary data
        if (builder.getPaymentMethod() instanceof CreditCardData) {

            var supplementaryDataList = new ArrayList<HashMap<String, Object>>();
            if (builder.getSupplementaryData() != null) {
                HashMap<String, ArrayList<String[]>> suppData = builder.getSupplementaryData();
                for (String type : suppData.keySet()) {
                    ArrayList<String[]> fields = suppData.get(type);

                    List<String> flatList = fields.stream()
                            .flatMap(Arrays::stream)
                            .collect(Collectors.toList());
                    var supplementaryData = new HashMap<String, Object>();
                    if (type != null && !flatList.isEmpty()) {
                        supplementaryData.put("type", type);
                        supplementaryData.put("fields", flatList);

                        supplementaryDataList.add(supplementaryData);
                    }
                }

                order.set("supplementary_data", supplementaryDataList);
            }

            if (builder.getMiscProductData() != null) {
                setItemDetailsListForCreditCardVisaAft(builder, order);
            }
        }

        if (!requestBody.has("order") && !order.getKeys().isEmpty()) {
            requestBody.set("order", order);
        }

        return requestBody;
    }

    private static void setItemDetailsListForCreditCardVisaAft(AuthorizationBuilder builder, JsonDoc order) {

        if (builder.getMiscProductData() != null) {
            var items = new ArrayList<HashMap<String, Object>>();
            for (var product : builder.getMiscProductData()) {
                Integer qta = product.getQuantity() != null ? product.getQuantity() : 0;
                BigDecimal taxAmount = product.getTaxAmount() != null ? product.getTaxAmount() : new BigDecimal(0);
                BigDecimal unitAmount = product.getUnitPrice() != null ? product.getUnitPrice() : new BigDecimal(0);

                var item = new HashMap<String, Object>();

                item.put("reference", product.getProductId());
                item.put("label", product.getProductName());
                item.put("description", product.getDescription());
                item.put("quantity", qta);
                item.put("unit_amount", StringUtils.toNumeric(unitAmount));
                item.put("unit_currency", product.getUnitCurrency());
                item.put("tax_amount", StringUtils.toNumeric(taxAmount));

                items.add(item);
            }
            order.set("items", items);
        }
    }

    private static JsonDoc setItemDetailsListForCashpresso(AuthorizationBuilder builder, JsonDoc order) {
        BigDecimal taxTotalAmount = BigDecimal.ZERO;

        if (builder.getMiscProductData() != null) {
            var items = new ArrayList<HashMap<String, Object>>();
            for (var product : builder.getMiscProductData()) {
                Integer quantity = product.getQuantity() != null ? product.getQuantity() : 0;
                BigDecimal taxAmount = product.getTaxAmount() != null ? product.getTaxAmount() : BigDecimal.ZERO;
                BigDecimal unitAmount = product.getUnitPrice() != null ? product.getUnitPrice() : BigDecimal.ZERO;

                var item = new HashMap<String, Object>();
                item.put("quantity", quantity.toString());
                item.put("unit_amount", formatCashpressoAmount(unitAmount));
                item.put("tax_amount", formatCashpressoAmount(taxAmount));

                if (product.getDescription() != null && !product.getDescription().isEmpty())
                    item.put("description", product.getDescription());

                if (product.getReference() != null && !product.getReference().isEmpty())
                    item.put("reference", product.getReference());

                if (product.getLabel() != null && !product.getLabel().isEmpty())
                    item.put("label", product.getLabel());

                if (product.getProductCode() != null && !product.getProductCode().isEmpty())
                    item.put("product_code", product.getProductCode());

                items.add(item);

                taxTotalAmount = taxTotalAmount.add(taxAmount);
            }

            order.set("tax_amount", formatCashpressoAmount(taxTotalAmount));
            order.set("items", items);
        }

        return order;
    }

    private static boolean isCashpressoAlternativePayment(AlternativePaymentMethod paymentMethod) {
        return paymentMethod != null && paymentMethod.getAlternativePaymentMethodType() == AlternativePaymentType.CASHPRESSO;
    }

    private static boolean isBlikLevelZeroAlternativePayment(AlternativePaymentMethod paymentMethod) {
        return paymentMethod != null
                && paymentMethod.getAlternativePaymentMethodType() == AlternativePaymentType.BLIK
                && paymentMethod.getMode() == AlternativePaymentMethodMode.LEVEL_ZERO;
    }

    private static void validateBlikLevelZero(AlternativePaymentMethod paymentMethod, AuthorizationBuilder builder)
            throws UnsupportedTransactionException {
        if (paymentMethod.getMode() != AlternativePaymentMethodMode.LEVEL_ZERO) {
            return;
        }

        if (paymentMethod.getAlternativePaymentMethodType() != AlternativePaymentType.BLIK) {
            throw new UnsupportedTransactionException("BLIK level_zero is only supported for provider BLIK.");
        }

        if (StringUtils.isNullOrEmpty(paymentMethod.getPaymentCodeInitiator()) || StringUtils.isNullOrEmpty(paymentMethod.getPaymentCode())) {
            throw new UnsupportedTransactionException("BLIK level_zero requires payment_code_initiator and payment_code.");
        }
    }

    private static String formatCashpressoAmount(BigDecimal amount) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) == 0) {
            return "0";
        }
        return StringUtils.toNumeric(amount);
    }

    private static void validateCashpressoRegion(String country) throws UnsupportedTransactionException {
        String normalizedCountry = country != null ? country.toUpperCase(Locale.ENGLISH) : "";
        if (!CASHPRESSO_SUPPORTED_COUNTRIES.contains(normalizedCountry)) {
            throw new UnsupportedTransactionException("Cashpresso is only supported for GPAPI country DE or AT.");
        }
    }

    private static boolean isCashpressoEnabledForPayByLink(PayByLinkData payByLinkData) {
        if (payByLinkData == null) {
            return false;
        }

        String[] allowedPaymentMethods = payByLinkData.getAllowedPaymentMethods();
        if (allowedPaymentMethods != null) {
            for (String paymentMethod : allowedPaymentMethods) {
                if (AlternativePaymentType.CASHPRESSO.name().equalsIgnoreCase(paymentMethod)) {
                    return true;
                }
            }
        }

        return payByLinkData.getPaymentMethodConfiguration() != null
                && payByLinkData.getPaymentMethodConfiguration().getCashpressoPaymentPlans() != null
                && payByLinkData.getPaymentMethodConfiguration().getCashpressoPaymentPlans().length > 0;
    }

    private static List<String> mapCashpressoPaymentPlans(CashpressoPaymentPlan[] plans) {
        List<String> paymentPlans = new ArrayList<>();
        for (CashpressoPaymentPlan plan : plans) {
            if (plan != null) {
                paymentPlans.add(plan.name());
            }
        }
        return paymentPlans;
    }

    private static void validateCashpressoPayIn3MinimumAmount(CashpressoPaymentPlan plan, BigDecimal amount)
            throws UnsupportedTransactionException {
        if (plan == CashpressoPaymentPlan.PAY_IN_3_INSTALLMENTS) {
            validateCashpressoMinimumAmount(amount);
        }
    }

    private static void validateCashpressoPayIn3MinimumAmount(CashpressoPaymentPlan[] plans, BigDecimal amount)
            throws UnsupportedTransactionException {
        if (plans == null) {
            return;
        }

        for (CashpressoPaymentPlan plan : plans) {
            if (plan == CashpressoPaymentPlan.PAY_IN_3_INSTALLMENTS) {
                validateCashpressoMinimumAmount(amount);
                return;
            }
        }
    }

    private static void validateCashpressoMinimumAmount(BigDecimal amount) throws UnsupportedTransactionException {
        String amountInMinorUnits = StringUtils.toNumeric(amount);
        if (StringUtils.isNullOrEmpty(amountInMinorUnits)) {
            throw new UnsupportedTransactionException("Cashpresso PAY_IN_3_INSTALLMENTS requires amount of 15000 or more (minor units).");
        }
        BigDecimal minorUnits;
        try {
            minorUnits = new BigDecimal(amountInMinorUnits);
        } catch (NumberFormatException ex) {
            throw new UnsupportedTransactionException("Cashpresso amount could not be parsed to minor units.");
        }
        if (minorUnits.compareTo(CASHPRESSO_PAY_IN_3_MIN_MINOR_UNITS) < 0) {
            throw new UnsupportedTransactionException("Cashpresso PAY_IN_3_INSTALLMENTS requires amount of 15000 or more (minor units).");
        }
    }

    private static String getCvvIndicator(CvnPresenceIndicator cvnPresenceIndicator) {
        if (cvnPresenceIndicator == null) return "";
        switch (cvnPresenceIndicator) {
            case Present:
                return "PRESENT";
            case Illegible:
                return "ILLEGIBLE";
            case NotOnCard:
                return "NOT_ON_CARD";
            default:
                return "NOT_PRESENT";
        }
    }

    private static String getChipCondition(EmvChipCondition emvChipCondition) {
        if (emvChipCondition == null) return "";
        switch (emvChipCondition) {
            case ChipFailPreviousSuccess:
                return "PREV_SUCCESS";
            case ChipFailPreviousFail:
                return "PREV_FAILED";
            default:
                return "UNKNOWN";
        }
    }


    private static JsonDoc setInstallmentData(InstallmentData installmentData)
    {
        JsonDoc installment = new JsonDoc();
        installment
                .set("program", installmentData.getProgram())
                .set("mode", installmentData.getMode())
                .set("count", installmentData.getCount())
                .set("grace_period_count", installmentData.getGracePeriodCount());
        return installment;
    }

    private static JsonDoc setVisaInstallmentData(InstallmentData installmentData)
    {
        JsonDoc installment = new JsonDoc();
        installment
                .set("program", installmentData.getProgram())
                .set("mode", installmentData.getMode())
                .set("count", installmentData.getCount())
                .set("grace_period_count", installmentData.getGracePeriodCount())
                .set("reference", installmentData.getReference())
                .set("funding_mode", installmentData.getFundingMode())
                .set("eligible_plans", installmentData.getEligiblePlans())
                .set("terms", new JsonDoc()
                        .set("max_time_unit_number", installmentData.getTerms() != null ? installmentData.getTerms().getMaxTimeUnitNumber() : null)
                        .set("max_amount", installmentData.getTerms() != null ? installmentData.getTerms().getMaxAmount() : null)
                        .set("language", installmentData.getTerms() != null ? installmentData.getTerms().getLanguage() : null)
                        .set("version", installmentData.getTerms() != null ? installmentData.getTerms().getVersion() : null));
        return installment;
    }



}
