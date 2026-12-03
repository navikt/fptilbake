package no.nav.foreldrepenger.tilbakekreving.datavarehus.saksstatistikk;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.validation.Validation;
import jakarta.validation.Validator;

import no.nav.foreldrepenger.tilbakekreving.behandlingslager.task.ProsessTaskDataWrapper;
import no.nav.foreldrepenger.tilbakekreving.datavarehus.saksstatistikk.aiven.AivenVedtakKafkaProducer;
import no.nav.foreldrepenger.tilbakekreving.kontrakter.vedtak.VedtakOppsummering;
import no.nav.vedtak.felles.prosesstask.api.ProsessTask;
import no.nav.vedtak.felles.prosesstask.api.ProsessTaskData;
import no.nav.vedtak.felles.prosesstask.api.ProsessTaskHandler;

@ApplicationScoped
@ProsessTask(value = "dvh.send.vedtak", prioritet = 2)
public class SendVedtakHendelserTilDvhTask implements ProsessTaskHandler {

    private VedtakOppsummeringTjeneste vedtakOppsummeringTjeneste;
    private AivenVedtakKafkaProducer aivenVedtakKafkaProducer;

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    SendVedtakHendelserTilDvhTask() {
        // for CDI
    }

    @Inject
    public SendVedtakHendelserTilDvhTask(VedtakOppsummeringTjeneste vedtakOppsummeringTjeneste,
                                         AivenVedtakKafkaProducer aivenVedtakKafkaProducer) {
        this.vedtakOppsummeringTjeneste = vedtakOppsummeringTjeneste;
        this.aivenVedtakKafkaProducer = aivenVedtakKafkaProducer;
    }

    @Override
    public void doTask(ProsessTaskData prosessTaskData) {
        long behandlingId = ProsessTaskDataWrapper.wrap(prosessTaskData).getBehandlingId();
        VedtakOppsummering vedtakOppsummering = vedtakOppsummeringTjeneste.hentVedtakOppsummering(behandlingId);
        validate(vedtakOppsummering);
        aivenVedtakKafkaProducer.sendMelding(vedtakOppsummering);
    }

    private void validate(Object object) {
        var valideringsfeil = validator.validate(object);
        if (!valideringsfeil.isEmpty()) {
            throw new IllegalArgumentException("Valideringsfeil for " + object.getClass().getName() + ": Valideringsfeil:" + valideringsfeil);
        }
    }
}
