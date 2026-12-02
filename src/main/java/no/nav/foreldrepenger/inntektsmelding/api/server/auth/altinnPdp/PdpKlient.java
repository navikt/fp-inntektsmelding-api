package no.nav.foreldrepenger.inntektsmelding.api.server.auth.altinnPdp;

import java.net.URI;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Metrics;
import no.nav.foreldrepenger.inntektsmelding.api.server.auth.altinn.AltinnTokenExchangeKlient;
import no.nav.foreldrepenger.konfig.Environment;
import no.nav.vedtak.felles.integrasjon.rest.RestClient;
import no.nav.vedtak.felles.integrasjon.rest.RestClientConfig;
import no.nav.vedtak.felles.integrasjon.rest.RestConfig;
import no.nav.vedtak.felles.integrasjon.rest.RestRequest;
import no.nav.vedtak.felles.integrasjon.rest.TokenFlow;
import no.nav.vedtak.util.LRUCache;

@RestClientConfig(tokenConfig = TokenFlow.NO_AUTH_NEEDED, endpointProperty = "altinn.tre.base.url", endpointDefault = "https://platform.altinn.no")
public class PdpKlient {
    private static final Environment ENV = Environment.current();
    private static final Logger logger = LoggerFactory.getLogger(PdpKlient.class);
    private static final Logger secureLogger = LoggerFactory.getLogger("secureLogger");

    // Bestemmer hvor lenge en tilbaketrukket tilgang i Altinn fortsatt kan gi tilgang her.
    private static final long TILGANG_CACHE_TTL_MS = TimeUnit.MINUTES.toMillis(5);
    private static final int TILGANG_CACHE_STØRRELSE = 10_000;
    private static final Counter CACHE_TREFF = Metrics.counter("fp.altinn.tilgang.cache", "resultat", "treff");
    private static final Counter CACHE_BOM = Metrics.counter("fp.altinn.tilgang.cache", "resultat", "bom");

    private final String baseUrl;
    private final String subscriptionKey;
    private static PdpKlient instance;
    private final RestClient restClient;
    private final AltinnTokenExchangeKlient altinnTokenExchangeKlient;
    private final LRUCache<String, Boolean> innvilgetTilgangCache = new LRUCache<>(TILGANG_CACHE_STØRRELSE, TILGANG_CACHE_TTL_MS);


    private PdpKlient() {
        this(RestClient.client(),
            AltinnTokenExchangeKlient.instance(),
            ENV.getRequiredProperty("altinn.tre.base.url"),
            ENV.getRequiredProperty("ALTINN_TRE_SUBSCRIPTION_KEY"));
    }

    PdpKlient(RestClient restClient, AltinnTokenExchangeKlient altinnTokenExchangeKlient, String baseUrl, String subscriptionKey) {
        this.restClient = restClient;
        this.altinnTokenExchangeKlient = altinnTokenExchangeKlient;
        this.baseUrl = baseUrl;
        this.subscriptionKey = subscriptionKey;
    }

    public static synchronized PdpKlient instance() {
        var inst = instance;
        if (inst == null) {
            inst = new PdpKlient();
            instance = inst;
        }
        return inst;
    }

    // cacher kun Permit
    public boolean systemHarRettighetForOrganisasjon(String systembrukerId, String orgnummer, String ressurs) throws PdpClientException {
        var cacheKey = cacheKey(systembrukerId, orgnummer, ressurs);
        if (cacheKey != null && innvilgetTilgangCache.get(cacheKey) != null) {
            CACHE_TREFF.increment();
            return true;
        }
        CACHE_BOM.increment();
        var harTilgang = pdpKall(new System(systembrukerId, "urn:altinn:systemuser:uuid"), orgnummer, ressurs).harTilgang();
        if (harTilgang && cacheKey != null) {
            innvilgetTilgangCache.put(cacheKey, Boolean.TRUE);
        }
        return harTilgang;
    }

    private static String cacheKey(String systembrukerId, String orgnummer, String ressurs) {
        if (systembrukerId == null || orgnummer == null || ressurs == null) {
            return null;
        }
        return systembrukerId + "|" + orgnummer + "|" + ressurs;
    }

    private PdpResponse pdpKall(System system, String orgnummer, String ressurs) throws PdpClientException {
        if (orgnummer == null) {
            String message = "Ingen organisasjonsnumre gitt for pdp-kall";
            logger.warn(message);
            secureLogger.warn(message);
            throw new IllegalArgumentException(message);
        }

        if (ressurs == null) {
            String message = "Ingen ressurser gitt for pdp-kall";
            logger.warn(message);
            secureLogger.warn(message);
            throw new IllegalArgumentException(message);
        }

        PdpRequest pdpRequest = PdpRequestUtil.lagPdpRequest(system, orgnummer, ressurs);
        secureLogger.debug("PDP kall for {}: {}", ressurs, pdpRequest);

        try {
            RestRequest request = RestRequest.newPOSTJson(pdpRequest,
                    URI.create(baseUrl + "/authorization/api/v1/authorize"),
                    RestConfig.forClient(PdpKlient.class))
                .header("Ocp-Apim-Subscription-Key", subscriptionKey)
                .otherAuthorizationSupplier(altinnTokenExchangeKlient::hentAltinn3Token);

            var pdpResponse = restClient.send(request, PdpResponse.class);

            if (ENV.isProd()) {
                secureLogger.debug("PDP respons: {}", pdpResponse);
            } else {
                logger.info("PDP respons: {}", pdpResponse);
            }
            if (!pdpResponse.harTilgang()) {
                secureLogger.warn("PDP avslo tilgang for ressurs {}: {}", ressurs, pdpResponse);
            }
            return pdpResponse;
        } catch (Exception e) {
            String message = "Feil ved kall til pdp endepunkt";
            if (ENV.isProd()) {
                logger.error(message);
                secureLogger.error(message, e);
            } else {
                logger.error(message, e);
            }
            throw new PdpClientException();
        }
    }

    public record System(String id, String attributeId) {
    }

    static class PdpClientException extends Exception {
        public PdpClientException() {
            super("Feil ved kall til pdp endepunkt");
        }
    }
}
