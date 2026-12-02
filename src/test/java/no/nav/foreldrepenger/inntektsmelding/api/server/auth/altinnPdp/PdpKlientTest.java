package no.nav.foreldrepenger.inntektsmelding.api.server.auth.altinnPdp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import no.nav.foreldrepenger.inntektsmelding.api.server.auth.altinn.AltinnTokenExchangeKlient;
import no.nav.vedtak.felles.integrasjon.rest.RestClient;
import no.nav.vedtak.felles.integrasjon.rest.RestRequest;

class PdpKlientTest {

    private static final String SYSTEMBRUKER = "systembruker-uuid";
    private static final String ORGNR = "999999999";
    private static final String ANNET_ORGNR = "888888888";
    private static final String RESSURS = "nav_foreldrepenger_inntektsmelding";

    private RestClient restClient;
    private PdpKlient pdpKlient;

    @BeforeEach
    void setUp() {
        restClient = mock(RestClient.class);
        pdpKlient = new PdpKlient(restClient, mock(AltinnTokenExchangeKlient.class), "http://localhost", "nøkkel");
    }

    @Test
    void skal_cache_innvilget_tilgang() throws Exception {
        when(restClient.send(any(RestRequest.class), eq(PdpResponse.class))).thenReturn(svar(PdpResponse.Decision.Permit));

        assertThat(pdpKlient.systemHarRettighetForOrganisasjon(SYSTEMBRUKER, ORGNR, RESSURS)).isTrue();
        assertThat(pdpKlient.systemHarRettighetForOrganisasjon(SYSTEMBRUKER, ORGNR, RESSURS)).isTrue();

        verify(restClient, times(1)).send(any(RestRequest.class), eq(PdpResponse.class));
    }

    @Test
    void skal_ikke_cache_avslag() throws Exception {
        when(restClient.send(any(RestRequest.class), eq(PdpResponse.class)))
            .thenReturn(svar(PdpResponse.Decision.Deny))
            .thenReturn(svar(PdpResponse.Decision.Permit));

        assertThat(pdpKlient.systemHarRettighetForOrganisasjon(SYSTEMBRUKER, ORGNR, RESSURS)).isFalse();
        assertThat(pdpKlient.systemHarRettighetForOrganisasjon(SYSTEMBRUKER, ORGNR, RESSURS)).isTrue();

        verify(restClient, times(2)).send(any(RestRequest.class), eq(PdpResponse.class));
    }

    @Test
    void skal_ikke_gjenbruke_tilgang_på_tvers_av_organisasjoner() throws Exception {
        when(restClient.send(any(RestRequest.class), eq(PdpResponse.class)))
            .thenReturn(svar(PdpResponse.Decision.Permit))
            .thenReturn(svar(PdpResponse.Decision.Deny));

        assertThat(pdpKlient.systemHarRettighetForOrganisasjon(SYSTEMBRUKER, ORGNR, RESSURS)).isTrue();
        assertThat(pdpKlient.systemHarRettighetForOrganisasjon(SYSTEMBRUKER, ANNET_ORGNR, RESSURS)).isFalse();

        verify(restClient, times(2)).send(any(RestRequest.class), eq(PdpResponse.class));
    }

    private static PdpResponse svar(PdpResponse.Decision decision) {
        return new PdpResponse(List.of(new PdpResponse.DecisionResult(decision)));
    }
}
