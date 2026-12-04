package no.nav.foreldrepenger.inntektsmelding.api.server.auth;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.TimeUnit;

import jakarta.ws.rs.core.Response;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.opentelemetry.api.trace.Span;
import no.nav.foreldrepenger.inntektsmelding.api.server.exceptions.EksponertFeilmelding;
import no.nav.foreldrepenger.inntektsmelding.api.server.exceptions.InntektsmeldingAPIException;
import no.nav.foreldrepenger.konfig.Environment;
import no.nav.vedtak.log.mdc.MDCOperations;
import no.nav.vedtak.sikkerhet.kontekst.KontekstHolder;
import no.nav.vedtak.sikkerhet.oidc.token.TokenString;
import no.nav.vedtak.sikkerhet.oidc.token.texas.IdProvider;
import no.nav.vedtak.sikkerhet.oidc.token.texas.IntrospectTokenRequest;
import no.nav.vedtak.sikkerhet.oidc.token.texas.IntrospectTokenResponse;
import no.nav.vedtak.sikkerhet.oidc.token.texas.TexasTokenKlient;
import no.nav.vedtak.util.LRUCache;

public class AuthTjeneste {
    private static final Environment ENV = Environment.current();
    private static final Logger LOG = LoggerFactory.getLogger(AuthTjeneste.class);
    static final String SPAN_ATTRIBUTT_CONSUMER_ID = "consumer.id";
    private final LRUCache<String, IntrospectTokenResponse> tokenCache;
    private static final long TOKEN_CACHE_TTL_MS = TimeUnit.MINUTES.toMillis(10);
    private static final int TOKEN_CACHE_STØRRELSE = 10_000;

    private final TexasTokenKlient tokenKlient;

    private static AuthTjeneste instance;

    public AuthTjeneste() {
        this(TexasTokenKlient.instance());
    }

    protected AuthTjeneste(TexasTokenKlient tokenKlient) {
        this.tokenKlient = tokenKlient;
        this.tokenCache = new LRUCache<>(TOKEN_CACHE_STØRRELSE, TOKEN_CACHE_TTL_MS);
    }

    public static synchronized AuthTjeneste instance() {
        var inst = instance;
        if (inst == null) {
            inst = new AuthTjeneste();
            instance = inst;
        }
        return inst;
    }

    public void validerOgSettKontekst(TokenString tokenString) {

        var response = hentValidertToken(tokenString);

        settConsumerIdForSporing(response);

        List<String> scopes = List.of(response.scope().split(" "));
        var gyldigScope = "nav:inntektsmelding/foreldrepenger";
        boolean harGyldigScope = scopes.stream().anyMatch(s -> s.equals(gyldigScope));

        if (!harGyldigScope) {
            LOG.info("Token har feil scope. Token introspect respons: {}", response.error());
            throw new InntektsmeldingAPIException(EksponertFeilmelding.FEIL_SCOPE, Response.Status.UNAUTHORIZED);
        }

        if (response.authorization_details() == null || response.authorization_details().isEmpty()) {
            throw new InntektsmeldingAPIException(EksponertFeilmelding.UGYLDIG_TOKEN, Response.Status.UNAUTHORIZED);
        }
        var tokenKontekst = new TokenKontekst(
            response.consumer().id(),
            response.consumer().id(),
            response.authorization_details().getFirst().systemuser_org().id(),
            response.authorization_details().getFirst().systemuser_id().getFirst());

        if (!ENV.isProd()) {
            var systemuserOrg = response.authorization_details().getFirst().systemuser_org().id();
            var systemuserId = response.authorization_details().getFirst().systemuser_id().getFirst();
            LOG.info("Token validering vellykket, consumerId: {}, systemuser_org: {}, systemuser_id: {}",
                response.consumer().id(),
                systemuserOrg.substring(Math.max(0, systemuserOrg.length() - 3)),
                systemuserId.substring(Math.max(0, systemuserId.length() - 3)));
        }

        KontekstHolder.setKontekst(tokenKontekst);
    }

    private IntrospectTokenResponse hentValidertToken(TokenString tokenString) {
        var token = tokenString.token();
        var cached = tokenCache.get(token);
        if (cached != null && aktivtToken(cached)) {
            return cached;
        }
        var hentet = tokenKlient.introspectToken(new IntrospectTokenRequest(IdProvider.MASKINPORTEN, token));
        if (!hentet.active()) {
            LOG.info("Token er inaktivt. Token introspect respons: {}", hentet.error());
            tokenCache.remove(token);
            throw new InntektsmeldingAPIException(EksponertFeilmelding.UTGAATT_TOKEN, Response.Status.UNAUTHORIZED);
        }
        tokenCache.put(token, hentet);
        return hentet;
    }

    private boolean aktivtToken(IntrospectTokenResponse response) {
        return response.active() && response.exp() != null
            && System.currentTimeMillis() < Instant.ofEpochSecond(response.exp()).toEpochMilli();
    }

    // consumerId er LPS-leverandørens orgnummer fra Maskinporten (ikke personopplysning)
    private static void settConsumerIdForSporing(IntrospectTokenResponse response) {
        if (response.consumer() == null || response.consumer().id() == null) {
            return;
        }
        var consumerId = response.consumer().id();
        MDCOperations.putConsumerId(consumerId);
        Span.current().setAttribute(SPAN_ATTRIBUTT_CONSUMER_ID, consumerId);
    }
}
