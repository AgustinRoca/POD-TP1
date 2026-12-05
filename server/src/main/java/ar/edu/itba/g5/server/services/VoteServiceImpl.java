package ar.edu.itba.g5.server.services;

import ar.edu.itba.g5.server.services.utils.ElectionEvents;
import ar.edu.itba.g5.server.services.utils.ElectionStatusAware;
import ar.edu.itba.g5.server.services.utils.ElectionEventBus;
import ar.edu.itba.g5.server.vote.FPTPVoting;
import ar.edu.itba.g5.server.vote.SPAVVoting;
import ar.edu.itba.g5.server.vote.STARVoting;
import ar.edu.itba.g5.server.vote.VoteCachedResults;
import exceptions.ElectionFinishedException;
import exceptions.ElectionNotStartedException;
import models.*;
import models.vote.VoteResult;
import models.vote.VoteResultFactory;
import models.vote.fptp.FPTPResults;
import models.vote.spav.SPAVResults;
import models.vote.spav.SPAVRoundResult;
import models.vote.star.*;
import service.QueryService;
import service.VoteService;

import java.rmi.RemoteException;
import java.rmi.server.UnicastRemoteObject;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Phaser;

public class VoteServiceImpl extends UnicastRemoteObject implements VoteService, QueryService {
    private final ElectionStatusAware electionStatusAware;

    private final STARVoting nationalSTARVoting = new STARVoting();
    private final FPTPVoting nationalFPTPVoting = new FPTPVoting();

    private Map<Province, SPAVVoting> provinceSPAVVoting = new HashMap<>();
    private Map<Province, FPTPVoting> provinceFPTPVoting = new HashMap<>();

    private final Map<PollingStation, FPTPVoting> pollingStationFPTPVoting = new ConcurrentHashMap<>();

    private final VoteCachedResults cachedResults;

    public VoteServiceImpl(ElectionStatusAware electionStatusAware) throws RemoteException {
        this.electionStatusAware = electionStatusAware;

        for (Province province : Province.values()) {
            this.provinceSPAVVoting.put(province, new SPAVVoting());
            this.provinceFPTPVoting.put(province, new FPTPVoting());
        }

        this.provinceSPAVVoting = Collections.unmodifiableMap(this.provinceSPAVVoting);
        this.provinceFPTPVoting = Collections.unmodifiableMap(this.provinceFPTPVoting);

        this.cachedResults = new VoteCachedResults(this.nationalSTARVoting, this.provinceSPAVVoting,
                this.pollingStationFPTPVoting);
    }

    @Override
    public void vote(Vote vote) throws ElectionNotStartedException, ElectionFinishedException, RemoteException {
        validate(vote);
        if (!this.hasElectionStarted()) throw new ElectionNotStartedException();

        // El register permite saber que un thread llego, es como incrementar un contador
        // Permite que si justo se llama a cerrar comicios, se quede esperando hasta realmente cerrarlos.
        // Se registra antes de mirar closing(): si el cierre ya empezo el voto se rechaza, y si no,
        // el cierre espera a que este voto termine. Asi ningun voto aceptado queda afuera del conteo
        Phaser phaser = this.electionStatusAware.getElectionPhaser();
        phaser.register();
        try {
            if (this.electionStatusAware.closing()) throw new ElectionFinishedException();

            this.registerVote(vote);
        } finally {
            // Marco que arriva y deregistro el thread actual para desbloquear ejecucion
            // en AdminService. Es como decrementar el contador. Va en el finally para que un
            // error al registrar el voto no deje al cierre esperando para siempre
            phaser.arriveAndDeregister();
        }
    }

    @Override
    public VoteResult<FPTPResults, STARResults> nationalResults() {
        if (!this.hasElectionStarted()) throw new ElectionNotStartedException();

        if (this.isElectionOpen())
            return VoteResultFactory.withOpenElection(this.nationalFPTPVoting.getResults());

        return VoteResultFactory.withFinishedElection(this.cachedResults.getNationalResults());
    }

    @Override
    public VoteResult<FPTPResults, SPAVResults> provinceResults(Province province) {
        if (!this.hasElectionStarted()) throw new ElectionNotStartedException();

        if (this.isElectionOpen())
            return VoteResultFactory.withOpenElection(this.provinceFPTPVoting.get(province).getResults());

        return VoteResultFactory.withFinishedElection(this.cachedResults.getProvinceResults(province));
    }

    @Override
    public VoteResult<FPTPResults, FPTPResults> pollingStationResults(PollingStation pollingStation) {
        if (!this.hasElectionStarted()) throw new ElectionNotStartedException();

        if (this.isElectionOpen())
            return VoteResultFactory.withOpenElection(this.pollingStationFPTPVoting.getOrDefault(pollingStation,
                    new FPTPVoting()).getResults());

        return VoteResultFactory.withFinishedElection(this.cachedResults.getPollingStationResults(pollingStation));
    }

    private void registerVote(Vote vote) {
        this.nationalFPTPVoting.registerVote(vote.getFPTPVote());
        this.nationalSTARVoting.registerVote(vote.getSTARVotes());

        this.provinceSPAVVoting.get(vote.getProvince()).registerVote(vote.getSPAVVotes());
        this.provinceFPTPVoting.get(vote.getProvince()).registerVote(vote.getFPTPVote());

        // computeIfAbsent es atomico: dos votos de una mesa nueva no crean dos conteos
        this.pollingStationFPTPVoting.computeIfAbsent(vote.getPollingStation(), pollingStation -> new FPTPVoting())
                .registerVote(vote.getFPTPVote());

        ElectionEventBus.eventBus.fire(ElectionEvents.getEvent(vote.getFPTPVote(), vote.getPollingStation()));
    }

    // Los votos llegan de cualquier cliente RMI: uno incompleto se rechaza antes de contar nada
    private static void validate(Vote vote) {
        if (vote == null || vote.getPollingStation() == null || vote.getProvince() == null
                || vote.getSTARVotes() == null || vote.getFPTPVote() == null)
            throw new IllegalArgumentException("Invalid vote: it needs a polling station, a province, the scores " +
                    "and the FPTP party");

        for (Map.Entry<Party, Integer> score : vote.getSTARVotes().entrySet()) {
            if (score.getKey() == null || score.getValue() == null || score.getValue() < 0)
                throw new IllegalArgumentException("Invalid vote: every score needs a party and a value of 0 or more");
        }
    }

    private boolean isElectionOpen() {
        return this.electionStatusAware.getElectionStatus() == ElectionStatus.OPEN;
    }

    private boolean hasElectionStarted() {
        return this.electionStatusAware.getElectionStatus() != ElectionStatus.UNINITIALIZED;
    }
}
