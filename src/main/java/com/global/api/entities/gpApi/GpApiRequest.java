package com.global.api.entities.gpApi;

import com.global.api.entities.Request;
import com.global.api.serviceConfigs.GpApiConfig;
import com.global.api.utils.StringUtils;

public class GpApiRequest extends Request {

    public static final String ACCESS_TOKEN_ENDPOINT = "/accesstoken";

    public static final String TRANSACTION_ENDPOINT = "/transactions";

    public static final String PAYMENT_METHODS_ENDPOINT = "/payment-methods";

    public static final String VERIFICATIONS_ENDPOINT = "/verifications";

    public static final String DEPOSITS_ENDPOINT = "/settlement/deposits";

    public static final String DISPUTES_ENDPOINT = "/disputes";

    public static final String SETTLEMENT_DISPUTES_ENDPOINT = "/settlement/disputes";

    public static final String SETTLEMENT_TRANSACTIONS_ENDPOINT = "/settlement/transactions";

    public static final String AUTHENTICATIONS_ENDPOINT = "/authentications";

    public static final String BATCHES_ENDPOINT = "/batches";

    public static final String ACTIONS_ENDPOINT = "/actions";

    public static final String MERCHANT_MANAGEMENT_ENDPOINT = "/merchants";

    public static final String DCC_ENDPOINT = "/currency-conversions";

    public static final String PAYBYLINK_ENDPOINT = "/links";

    public static final String RISK_ASSESSMENTS = "/risk-assessments";

    public static final String ACCOUNTS_ENDPOINT = "/accounts";

    public static final String TRANSFER_ENDPOINT = "/transfers";

    public static final String DEVICE_ENDPOINT = "/devices";

    public static final String FILE_PROCESSING = "/files";

    public static final String PAYERS_ENDPOINT = "/payers";

    public static final String INSTALLMENT_ENDPOINT = "/installments";

    public static final String DECRYPT_ENDPOINT = "/decrypt";

    public static String getMerchantManagementUrl(GpApiConfig config) {
        String merchantManagementAccountId = getMerchantManagementAccountId(config);
        if (!StringUtils.isNullOrEmpty(merchantManagementAccountId)) {
            return ACCOUNTS_ENDPOINT + "/" + merchantManagementAccountId + MERCHANT_MANAGEMENT_ENDPOINT;
        }

        return MERCHANT_MANAGEMENT_ENDPOINT;
    }

    public static String getMerchantUrl(GpApiConfig config) {
        return getMerchantUrl(config, null);
    }

    public static String getMerchantUrl(GpApiConfig config, String merchantId) {
        String effectiveMerchantId = !StringUtils.isNullOrEmpty(merchantId) ? merchantId : getMerchantId(config);

        if (StringUtils.isNullOrEmpty(effectiveMerchantId)) {
            return "";
        }

        String merchantManagementAccountId = getMerchantManagementAccountId(config);
        if (!StringUtils.isNullOrEmpty(merchantManagementAccountId)) {
            return ACCOUNTS_ENDPOINT + "/" + merchantManagementAccountId + MERCHANT_MANAGEMENT_ENDPOINT + "/" + effectiveMerchantId;
        }

        return MERCHANT_MANAGEMENT_ENDPOINT + "/" + effectiveMerchantId;
    }

    private static String getMerchantManagementAccountId(GpApiConfig config) {
        if (config == null) {
            return null;
        }

        return config.getMerchantManagementAccountID();
    }

    private static String getMerchantId(GpApiConfig config) {
        if (config == null) {
            return null;
        }

        return config.getMerchantId();
    }
}