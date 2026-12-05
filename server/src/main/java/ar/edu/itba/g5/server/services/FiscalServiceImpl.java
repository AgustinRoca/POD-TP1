package ar.edu.itba.g5.server.services;

import ar.edu.itba.g5.server.services.utils.ElectionEventBus;
import ar.edu.itba.g5.server.services.utils.ElectionEvents;
import ar.edu.itba.g5.server.services.utils.ElectionStatusAware;
import exceptions.ElectionFinishedException;
import exceptions.ElectionStartedException;
import models.ElectionStatus;
import models.Party;
import models.PollingStation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import service.FiscalService;
import service.FiscalVoteCallback;
import utils.Event;
import utils.EventListener;

import java.rmi.RemoteException;
import java.rmi.server.UnicastRemoteObject;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class FiscalServiceImpl extends UnicastRemoteObject implements FiscalService {
    private static final Logger logger = LoggerFactory.getLogger(FiscalServiceImpl.class);
    private final static int MAX_THREADS = 15;

    private final ElectionStatusAware electionStatusAware;
    // FIXME: No se si es lo mejor pero por ahora va
    private final ExecutorService executorService;

    public FiscalServiceImpl(ElectionStatusAware electionStatusAware) throws RemoteException {
        super();
        this.electionStatusAware = electionStatusAware;
        this.executorService = Executors.newFixedThreadPool(MAX_THREADS);
    }

    @Override
    public void registerFiscal(PollingStation pollingStation, Party party, FiscalVoteCallback callback) throws RemoteException, ElectionStartedException, ElectionFinishedException {
        if (this.electionStatusAware.getElectionStatus() == ElectionStatus.OPEN)
            throw new ElectionStartedException();
        if (this.electionStatusAware.getElectionStatus() == ElectionStatus.FINISHED)
            throw new ElectionFinishedException();

        String eventName = ElectionEvents.getEventName(party, pollingStation);
        ElectionEventBus.eventBus.register(eventName, new FiscalNotifier(eventName, callback));
    }

    // Avisa al fiscal de cada voto. Si su cliente deja de responder (se cerro o se cayo la red) se lo saca
    // del bus: si no, cada voto siguiente a su partido en su mesa volveria a ocupar un thread intentando avisarle
    private class FiscalNotifier implements EventListener {
        private final String eventName;
        private final FiscalVoteCallback callback;

        private FiscalNotifier(String eventName, FiscalVoteCallback callback) {
            this.eventName = eventName;
            this.callback = callback;
        }

        @Override
        public void handle(Event event) {
            executorService.execute(() -> {
                try {
                    this.callback.voteMade();
                } catch (RemoteException e) {
                    logger.info("A fiscal stopped responding and will not be notified again: {}", e.getMessage());
                    ElectionEventBus.eventBus.deregister(this.eventName, this);
                }
            });
        }
    }
}
