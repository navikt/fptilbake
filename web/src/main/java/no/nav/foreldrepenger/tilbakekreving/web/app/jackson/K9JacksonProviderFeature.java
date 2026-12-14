package no.nav.foreldrepenger.tilbakekreving.web.app.jackson;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.core.Configuration;
import jakarta.ws.rs.core.Feature;
import jakarta.ws.rs.core.FeatureContext;
import jakarta.ws.rs.ext.MessageBodyReader;
import jakarta.ws.rs.ext.MessageBodyWriter;

import tools.jackson.jakarta.rs.json.JacksonJsonProvider;

@ApplicationScoped
public class K9JacksonProviderFeature implements Feature {

    @Override
    public boolean configure(final FeatureContext context) {
        final Configuration config = context.getConfiguration();

        // Register Jackson.
        if (!config.isRegistered(JacksonJsonProvider.class)) {
            context.register(JacksonJsonProvider.class, MessageBodyReader.class, MessageBodyWriter.class);
        }

        return true;
    }
}
