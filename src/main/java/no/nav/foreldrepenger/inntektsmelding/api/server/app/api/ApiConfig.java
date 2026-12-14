package no.nav.foreldrepenger.inntektsmelding.api.server.app.api;

import static no.nav.foreldrepenger.inntektsmelding.api.server.app.api.CorrelationIdHeaderOpenApiFilter.CORRELATION_BESKRIVELSE;
import static no.nav.foreldrepenger.inntektsmelding.api.server.app.api.CorrelationIdHeaderOpenApiFilter.CORRELATION_HEADER_NAME;
import static no.nav.foreldrepenger.inntektsmelding.api.server.app.api.CorrelationIdHeaderOpenApiFilter.CORRELATION_PARAMETER_COMPONENT;

import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;

import jakarta.ws.rs.ApplicationPath;
import jakarta.ws.rs.core.Application;

import io.swagger.v3.oas.integration.GenericOpenApiContextBuilder;
import io.swagger.v3.oas.integration.OpenApiConfigurationException;
import io.swagger.v3.oas.integration.SwaggerConfiguration;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import io.swagger.v3.oas.models.tags.Tag;
import no.nav.foreldrepenger.inntektsmelding.api.server.auth.AutentiseringFilter;
import no.nav.foreldrepenger.inntektsmelding.api.server.exceptions.ConstraintViolationMapper;
import no.nav.foreldrepenger.inntektsmelding.api.server.exceptions.LokalRestExceptionMapper;
import no.nav.foreldrepenger.inntektsmelding.api.tjenester.eksterne.ForespørselRest;
import no.nav.foreldrepenger.inntektsmelding.api.tjenester.eksterne.InntektRest;
import no.nav.foreldrepenger.inntektsmelding.api.tjenester.eksterne.InntektsmeldingRest;
import no.nav.vedtak.exception.TekniskException;
import no.nav.vedtak.server.rest.RestSecureLogFeature;
import no.nav.vedtak.server.rest.jackson.JacksonContextResolver;
import no.nav.vedtak.server.rest.jackson.JacksonProviderFeature;

@ApplicationPath(ApiConfig.API_URI)
public class ApiConfig extends Application {

    public static final String API_URI = "/v1";

    public ApiConfig() {
        registerOpenApi();
    }

    @Override
    public Set<Class<?>> getClasses() {
        var classes = new HashSet<>(getApplicationClasses());
        // Felles rest-oppsett
        classes.add(JacksonProviderFeature.class);
        classes.add(JacksonContextResolver.class);
        // Lokal rest-variant - behold lokale exception mappers pga annet respons-body-objekt enn interne apps
        classes.add(JacksonExceptionMapper.class);
        classes.add(RestSecureLogFeature.class);
        classes.add(LokalRestExceptionMapper.class);
        classes.add(ConstraintViolationMapper.class);
        // Sikkerhet
        classes.add(AutentiseringFilter.class);
        classes.add(OpenApiRest.class);
        return Set.copyOf(classes);
    }

    private void registerOpenApi() {
        var oas = new OpenAPI().openapi("3.2.0");
        var info = new Info().title("Foreldrepenger inntektsmelding API")
            .version("1.0.0")
            .description("API for inntektsmelding for foreldrepenger og svangerskapspenger");

        var correlationHeader = new io.swagger.v3.oas.models.parameters.HeaderParameter()
            .name(CORRELATION_HEADER_NAME)
            .description(CORRELATION_BESKRIVELSE)
            .required(false)
            .schema(new io.swagger.v3.oas.models.media.UUIDSchema());

        if (oas.getComponents() == null) {
            oas.setComponents(new io.swagger.v3.oas.models.Components());
        }
        oas.getComponents().addParameters(CORRELATION_PARAMETER_COMPONENT, correlationHeader);

        oas.info(info).addServersItem(new Server())
            .addTagsItem(new Tag().name("Forespørsel om inntektsmelding").description("Endepunkter for å hente forespørsler NAV har sendt til arbeidsgiver"))
            .addTagsItem(new Tag().name("Inntektsmelding").description("Endepunkter for å sende inn og hente inntektsmeldinger"))
            .addTagsItem(new Tag().name("Inntekt").description("Endepunkter for å hente forslag til inntekt for en forespørsel"))
            .schemaRequirement("bearer", new SecurityScheme()
                .type(SecurityScheme.Type.HTTP)
                .scheme("bearer")
                .bearerFormat("JWT"))
            .addSecurityItem(new SecurityRequirement().addList("bearer"));
        var oasConfig = new SwaggerConfiguration().openAPI(oas)
            .prettyPrint(true)
            .filterClass(CorrelationIdHeaderOpenApiFilter.class.getName())
            .resourceClasses(getApplicationClasses().stream().map(Class::getName).collect(Collectors.toSet()));
        try {
            new GenericOpenApiContextBuilder<>().openApiConfiguration(oasConfig).buildContext(true).read();
        } catch (OpenApiConfigurationException e) {
            throw new TekniskException("OPEN-API", e.getMessage(), e);
        }
    }

    private Set<Class<?>> getApplicationClasses() {
        return Set.of(ForespørselRest.class, InntektsmeldingRest.class, InntektRest.class);
    }
}
