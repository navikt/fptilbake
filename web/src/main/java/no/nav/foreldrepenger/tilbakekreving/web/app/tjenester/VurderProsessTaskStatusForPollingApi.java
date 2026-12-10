package no.nav.foreldrepenger.tilbakekreving.web.app.tjenester;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import no.nav.foreldrepenger.tilbakekreving.web.app.tjenester.behandling.dto.AsyncPollingStatus;
import no.nav.vedtak.exception.TekniskException;
import no.nav.vedtak.felles.prosesstask.api.ProsessTaskData;
import no.nav.vedtak.felles.prosesstask.api.ProsessTaskStatus;

public class VurderProsessTaskStatusForPollingApi {

    private static final Logger LOG = LoggerFactory.getLogger(VurderProsessTaskStatusForPollingApi.class);

    private final String loggReferanse;

    private static class ProsessTaskFeilmelder {

        static TekniskException utsattKjøringAvProsessTask(String callId, String loggReferanse, String gruppe, Long taskId, ProsessTaskStatus taskStatus, LocalDateTime nesteKjøringEtter) {
            var feilmelding = String.format("[%1$s]. Forespørsel på behandling [id=%2$s] som er utsatt i påvente av task [id=%4$s], Gruppe [%3$s] kjøres ikke før senere. Task status=%5$s, planlagt neste kjøring=%6$s", callId, loggReferanse, gruppe, taskId, taskStatus, nesteKjøringEtter);
            return new TekniskException("FPT-193309", feilmelding);
        }

        static TekniskException venterPåSvar(String callId, String loggReferanse, String gruppe, Long id, ProsessTaskStatus status) {
            var feilmelding = String.format("[%1$s]. Forespørsel på behandling [id=%2$s] som venter på svar fra annet system (task [id=%4$s], gruppe [%3$s] kjøres ikke før det er mottatt). Task status=%5$s", callId, loggReferanse, gruppe, id, status);
            return new TekniskException("FPT-193310", feilmelding);
        }
    }

    public VurderProsessTaskStatusForPollingApi(String loggReferanse) {
        this.loggReferanse = loggReferanse;
    }

    public Optional<AsyncPollingStatus> sjekkStatusNesteProsessTask(String gruppe, Map<String, ProsessTaskData> nesteTask) {
        LocalDateTime maksTidFørNesteKjøring = LocalDateTime.now().plusMinutes(2);
        nesteTask = nesteTask.entrySet().stream()
                .filter(e -> e.getValue().getStatus().erIkkeKjørt()) // trenger ikke FERDIG
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));

        if (!nesteTask.isEmpty()) {
            Optional<ProsessTaskData> optTask = Optional.ofNullable(nesteTask.get(gruppe));
            if (optTask.isEmpty()) {
                // plukker neste til å polle på
                optTask = nesteTask.values().stream().findFirst();
            }

            if (optTask.isPresent()) {
                return sjekkStatus(maksTidFørNesteKjøring, optTask.get());
            }
        }
        return Optional.empty();
    }

    private Optional<AsyncPollingStatus> sjekkStatus(LocalDateTime maksTidFørNesteKjøring, ProsessTaskData task) {
        String gruppe = task.getGruppe();
        String callId = task.getPropertyValue("callId");
        ProsessTaskStatus taskStatus = task.getStatus();
        if (ProsessTaskStatus.KLAR.equals(taskStatus)) {
            return ventPåKlar(gruppe, maksTidFørNesteKjøring, task, callId);
        } else if (ProsessTaskStatus.VENTER_SVAR.equals(taskStatus)) {
            return ventPåSvar(gruppe, task, callId);
        } else {
            // dekker FEILET
            return håndterFeil(gruppe, task, callId);
        }
    }

    private Optional<AsyncPollingStatus> håndterFeil(String gruppe, ProsessTaskData task, String callId) {
        LOG.info("FPT-193308:[{}]. Forespørsel på fagsak [{}] som ikke kan fortsette, Problemer med task gruppe [{}]. Siste prosesstask[{}] status={}",
            callId, loggReferanse, gruppe, task.getId(), task.getStatus());

        AsyncPollingStatus status = new AsyncPollingStatus(AsyncPollingStatus.Status.HALTED, null, task.getSisteFeil());
        return Optional.of(status); // fortsett å polle på gruppe, er ikke ferdig.
    }

    private Optional<AsyncPollingStatus> ventPåSvar(String gruppe, ProsessTaskData task, String callId) {
        var feil = ProsessTaskFeilmelder.venterPåSvar(callId, loggReferanse, gruppe, task.getId(), task.getStatus());
        logInfo(feil);

        AsyncPollingStatus status = new AsyncPollingStatus(
                AsyncPollingStatus.Status.DELAYED,
                task.getNesteKjøringEtter(),
                feil.getMessage());

        return Optional.of(status); // er ikke ferdig, men ok å videresende til visning av behandling med feilmelding der.
    }

    private void logInfo(TekniskException feil) {
        LOG.info("{}: {}", feil.getKode(), feil.getMessage());
    }

    private Optional<AsyncPollingStatus> ventPåKlar(String gruppe, LocalDateTime maksTidFørNesteKjøring, ProsessTaskData task, String callId) {
        if (task.getNesteKjøringEtter().isBefore(maksTidFørNesteKjøring)) {

            AsyncPollingStatus status = new AsyncPollingStatus(
                    AsyncPollingStatus.Status.PENDING,
                    task.getNesteKjøringEtter(),
                    "Venter på " + task.taskType() + "[id: " + task.getId() + "]",
                    null, 500L);

            return Optional.of(status); // fortsett å polle på gruppe, er ikke ferdig.
        } else {
            var feil = ProsessTaskFeilmelder.utsattKjøringAvProsessTask(
                    callId, loggReferanse, gruppe, task.getId(), task.getStatus(), task.getNesteKjøringEtter());
            logInfo(feil);

            AsyncPollingStatus status = new AsyncPollingStatus(
                    AsyncPollingStatus.Status.DELAYED,
                    task.getNesteKjøringEtter(),
                    feil.getMessage());

            return Optional.of(status);
        }
    }

}
