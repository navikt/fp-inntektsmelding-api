package no.nav.foreldrepenger.inntektsmelding.api.tjenester.eksterne;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import io.swagger.v3.oas.annotations.media.Schema;
import no.nav.foreldrepenger.inntektsmelding.api.typer.YtelseType;

public record InntektsmeldingRequest(@NotNull @Valid UUID forespoerselId,
                                     @Pattern(
                                         regexp = "^\\d{11}$",
                                         message = "Fødselsnummer må bestå av 11 siffer"
                                     ) @NotNull String soekerFnr,
                                     @NotNull LocalDate startdato,
                                     @NotNull YtelseType ytelse,
                                     @NotNull @Valid InntektInfo inntekt,
                                     @Valid Refusjon refusjon,
                                     @NotNull List<@Valid Naturalytelse> naturalytelser,
                                     @NotNull Kontaktinformasjon kontaktinformasjon,
                                     @NotNull @Valid Avsender avsender) {


    public record InntektInfo(@NotNull @Min(0) @Max(Integer.MAX_VALUE) @Digits(integer = 20, fraction = 2) BigDecimal beloepPerMaaned, @NotNull List<Endringsaarsak> endringAarsaker) {
        public record Endringsaarsak(@Valid InntektsmeldingRequest.InntektInfo.Endringsaarsak.EndringsaarsakType aarsak,
                                     @Schema(description = "Datoen endringen gjelder fra og med. "
                                         + "Påkrevd for NyStilling, NyStillingsprosent, VarigLoennsendring, Tariffendring, Ferie, Permisjon, Permittering og Sykefravaer. "
                                         + "For Tariffendring og VarigLoennsendring må datoen være før inntektsmeldingens startdato.")
                                     LocalDate fom,
                                     @Schema(description = "Datoen perioden gjelder til og med. Påkrevd for Ferie, Permisjon, Permittering og Sykefravaer, "
                                         + "og kan da ikke være før fom. Ikke påkrevd for Tariffendring.")
                                     LocalDate tom,
                                     @Schema(description = "Datoen endringen ble kjent fra og med. Påkrevd for Tariffendring. "
                                         + "Feltet heter gjelderFra ved innsending, men returneres som bleKjentFom ved henting av inntektsmelding.")
                                     LocalDate gjelderFra) {
            public enum EndringsaarsakType {
                Bonus,
                Ferie,
                Ferietrekk,
                InntektIkkeRapportertEndaAordning,
                MangelfullRapporteringAordning,
                Nyansatt,
                NyStilling,
                NyStillingsprosent,
                Permisjon,
                Permittering,
                Sykefravaer,
                Tariffendring,
                VarigLoennsendring
            }
        }
    }
    public record Refusjon(@NotNull @Min(0) @Max(Integer.MAX_VALUE) @Digits(integer = 20, fraction = 2) BigDecimal beloepPerMaaned,
                           @NotNull List<@Valid RefusjonEndring> endringer) {
        public record RefusjonEndring(@NotNull @Min(0) @Max(Integer.MAX_VALUE) @Digits(integer = 20, fraction = 2) BigDecimal beloepPerMaaned, @NotNull LocalDate startdato) {}

    }

    public record Kontaktinformasjon(@NotNull String arbeidsgiverNavn,  @NotNull String arbeidsgiverTlf) {}

    public record Naturalytelse(@NotNull Naturalytelsetype naturalytelse,
                                @NotNull @Min(0) @Max(Integer.MAX_VALUE) @Digits(integer = 20, fraction = 2) BigDecimal beloepPerMaaned,
                                @NotNull LocalDate bortfallerFra,
                                LocalDate bortfallerTil) {
        public enum Naturalytelsetype {
            AksjerGrunnfondsbevisTilUnderkurs,
            Annet,
            Bedriftsbarnehageplass,
            BesoeksreiserHjemmetAnnet,
            Bil,
            Bolig,
            ElektroniskKommunikasjon,
            FriTransport,
            InnbetalingTilUtenlandskPensjonsordning,
            KostbesparelseIHjemmet,
            KostDager,
            KostDoegn,
            Losji,
            Opsjoner,
            RentefordelLaan,
            SkattepliktigDelForsikringer,
            TilskuddBarnehageplass,
            YrkebilTjenestligbehovKilometer,
            YrkebilTjenestligbehovListepris
            }

    }

    public record Avsender(@NotNull @Size(max = 200) String systemNavn, @NotNull @Size(max = 100) String systemVersjon) {

    }
}
