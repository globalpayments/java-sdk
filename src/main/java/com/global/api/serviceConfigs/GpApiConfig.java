package com.global.api.serviceConfigs;

import com.global.api.ConfiguredServices;
import com.global.api.entities.enums.*;
import com.global.api.entities.exceptions.ConfigurationException;
import com.global.api.entities.gpApi.GpApiSessionInfo;
import com.global.api.entities.gpApi.entities.AccessTokenInfo;
import com.global.api.entities.gpApi.entities.PorticoTokenConfig;
import com.global.api.gateways.GpApiConnector;
import com.global.api.gateways.IAccessTokenProvider;
import com.global.api.utils.StringUtils;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;

@Getter
@Setter
public class GpApiConfig extends GatewayConfig {
    // GP-API app Id
    @Accessors(chain = true)
    private String appId;           // For example: OWTP5ptQZKGj7EnvPt3uqO844XDBt8Oj

    // GP-API app Key
    @Accessors(chain = true)
    private String appKey;          // For example: abcDefgHijkLmn12

    // The time left in seconds before the token expires
    @Accessors(chain = true)
    private int secondsToExpire;

    // The time interval set for when the token will expire
    @Accessors(chain = true)
    private IntervalToExpire intervalToExpire;

    // GP-API channel
    private Channel channel = Channel.CardNotPresent;

    // GP-API language
    @Accessors(chain = true)
    private Language language = Language.English;

    // GP-API Country. Two letter ISO 3166 country
    @Accessors(chain = true)
    private String country = "US";

    // Three-letter ISO currency code for use with Card Present device processing
    @Accessors(chain = true)
    public String deviceCurrency = "USD";

    // The list of the permissions the integrator want the access token to have
    // public IStringConstant[] permissions;
    @Accessors(chain = true)
    private String[] permissions;

    @Accessors(chain = true)
    private RestrictedTokenType restrictedToken;

    // GP-API Access token information
    @Accessors(chain = true)
    private AccessTokenInfo accessTokenInfo;

    @Accessors(chain = true)
    private IAccessTokenProvider accessTokenProvider;

    // 3DSecure challenge return url
    private String challengeNotificationUrl;

    // 3DSecure method return url
    private String methodNotificationUrl;

    // 3DSecure merchant contact url
    private String merchantContactUrl;

    // When set, this Merchant ID will be prefixed all endpoint's urls. Example:
    // Endpoint:        /ucp/transactions
    // will become to:  /ucp/merchants/merchantId/transactions
    private String merchantId;

    // GP-API merchant management account id used to scope partner merchant requests.
    @Accessors(chain = true)
    private String merchantManagementAccountID;

    private String statusUrl;

    @Accessors(chain = true)
    // When true the header key: "x-gp-sdk" with value: "java;version=X.Y.Z" will be not be inserted on GpApiConnector requests
    private boolean isAndroid;

    public PorticoTokenConfig porticoTokenConfig;

    @Accessors(chain = true)
    private DataResidency dataResidency = DataResidency.NONE;

    public GpApiConfig() {
        super(GatewayProvider.GP_API);
    }

    public void configureContainer(ConfiguredServices services) {
        if (StringUtils.isNullOrEmpty(serviceUrl)) {

            boolean isEuResidency = dataResidency.equals(DataResidency.EU);
            boolean isTestEnvironment = environment.equals(Environment.TEST);

            if (isEuResidency) {
                if (environment.equals(Environment.QA)) {
                    serviceUrl = ServiceEndpoints.GP_API_QA_EU.getValue();
                } else {
                    serviceUrl = isTestEnvironment
                            ? ServiceEndpoints.GP_API_TEST_EU.getValue()
                            : ServiceEndpoints.GP_API_PRODUCTION_EU.getValue();
                }
            } else {
                serviceUrl = isTestEnvironment
                        ? ServiceEndpoints.GP_API_TEST.getValue()
                        : ServiceEndpoints.GP_API_PRODUCTION.getValue();
            }
        }

        if(accessTokenProvider == null) {
            accessTokenProvider = new GpApiSessionInfo();
        }

        GpApiConnector gpApiConnector = new GpApiConnector(this);

        gpApiConnector.setServiceUrl(serviceUrl);
        gpApiConnector.setEnableLogging(this.isEnableLogging());
        gpApiConnector.setRequestLogger(this.getRequestLogger());

        services.setGatewayConnector(gpApiConnector);

        services.setReportingService(gpApiConnector);

        services.setFraudService(gpApiConnector);

        services.setFileProcessingService(gpApiConnector);
        services.setRecurringConnector(gpApiConnector);

        services.setPayFacProvider(gpApiConnector);
        services.setSecure3dProvider(Secure3dVersion.ONE, gpApiConnector);
        services.setSecure3dProvider(Secure3dVersion.TWO, gpApiConnector);

        services.setInstallmentService(gpApiConnector);
    }

    @Override
    public void validate() throws ConfigurationException {
        super.validate();

        if ( accessTokenInfo == null && (appId == null || appKey == null))
            throw new ConfigurationException("accessTokenInfo or appId and appKey cannot be null.");
    }

}