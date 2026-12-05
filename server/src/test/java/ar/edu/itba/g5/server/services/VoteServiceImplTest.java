package ar.edu.itba.g5.server.services;

import exceptions.ElectionFinishedException;
import exceptions.ElectionNotStartedException;
import models.*;
import models.vote.fptp.FPTPResult;
import models.vote.spav.SPAVResult;
import models.vote.spav.SPAVResults;
import models.vote.spav.SPAVRoundResult;
import models.vote.star.STARFirstRoundResult;
import models.vote.star.STARResults;
import models.vote.star.STARSecondRoundResult;
import org.junit.Before;
import org.junit.Test;

import java.rmi.RemoteException;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.*;

public class VoteServiceImplTest {
    private static final double DELTA = 1e-9;

    private AdminServiceImpl adminService;
    private AdminServiceImpl adminServiceOpened;
    private AdminServiceImpl adminServiceClosed;
    private VoteServiceImpl voteService;
    private VoteServiceImpl voteServiceWithAdminServiceOpened;
    private VoteServiceImpl voteServiceWithAdminServiceClosed;
    private static final Vote vote1 = new Vote(new PollingStation(1000), Province.JUNGLE,
            new HashMap<Party, Integer>() {{
                put(Party.TIGER, 3);
                put(Party.LEOPARD, 2);
                put(Party.LYNX, 1);
            }}, Party.TIGER);

    private static final Vote vote2 = new Vote(new PollingStation(1001), Province.JUNGLE,
            new HashMap<Party, Integer>() {{
                put(Party.LYNX, 1);
                put(Party.TIGER, 1);
                put(Party.LEOPARD, 2);
            }}, Party.LYNX);

    private static final Vote vote3 = new Vote(new PollingStation(1000), Province.SAVANNAH, new HashMap<Party,
            Integer>() {{
        put(Party.TIGER, 3);
        put(Party.OWL, 2);
        put(Party.BUFFALO, 1);
    }}, Party.BUFFALO);


    @Before
    public void initializer() throws RemoteException {
        adminService = new AdminServiceImpl();
        voteService = new VoteServiceImpl(adminService);
        adminServiceOpened = new AdminServiceImpl();
        adminServiceOpened.open();
        voteServiceWithAdminServiceOpened = new VoteServiceImpl(adminServiceOpened);
        adminServiceClosed = new AdminServiceImpl();
        adminServiceClosed.open();
        adminServiceClosed.close();
        voteServiceWithAdminServiceClosed = new VoteServiceImpl(adminServiceClosed);
    }

    @Test
    public void voteActionFailElectionNotStarted() throws RemoteException {
        try {
            voteService.vote(vote1);
            fail("Voting before the election opens should fail");
        } catch (ElectionNotStartedException e) {
            assertEquals(ElectionStatus.UNINITIALIZED, adminService.getElectionStatus());
        }
    }

    @Test
    public void voteActionFailElectionFinished() throws RemoteException {
        try {
            voteServiceWithAdminServiceClosed.vote(vote1);
            fail("Voting after the election finished should fail");
        } catch (ElectionFinishedException e) {
            assertEquals(ElectionStatus.FINISHED, adminServiceClosed.getElectionStatus());
        }
    }

    @Test
    public void voteActionSuccessfullyCompleted() throws RemoteException {
        voteServiceWithAdminServiceOpened.vote(vote1);

        List<FPTPResult> results =
                voteServiceWithAdminServiceOpened.nationalResults().getWhileOpenResults().getSortedResultsList();
        assertEquals(1, results.size());
        assertEquals(Party.TIGER, results.get(0).getParty());
        assertEquals(100.0, results.get(0).getPercentage(), DELTA);
    }

    @Test
    public void TwoVoteActionSuccessfullyCompleted() throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(3);
        List<Future<?>> futures = new ArrayList<>();
        for (Vote vote : Arrays.asList(vote1, vote2, vote3)) {
            futures.add(executor.submit(() -> {
                voteServiceWithAdminServiceOpened.vote(vote);
                return null;
            }));
        }
        // get() hace fallar el test si algun voto fallo en su thread
        for (Future<?> future : futures) future.get();
        executor.shutdown();

        // Mesa 1000: un voto a TIGER y uno a BUFFALO; el empate va en orden alfabetico
        List<FPTPResult> results = voteServiceWithAdminServiceOpened.pollingStationResults(new PollingStation(1000))
                .getWhileOpenResults().getSortedResultsList();
        assertEquals(2, results.size());
        assertResult(Party.BUFFALO, 50.0, results.get(0));
        assertResult(Party.TIGER, 50.0, results.get(1));

        List<FPTPResult> results1 =
                voteServiceWithAdminServiceOpened.nationalResults().getWhileOpenResults().getSortedResultsList();
        assertEquals(3, results1.size());
        assertResult(Party.BUFFALO, 100.0 / 3, results1.get(0));
        assertResult(Party.LYNX, 100.0 / 3, results1.get(1));
        assertResult(Party.TIGER, 100.0 / 3, results1.get(2));

        // La provincia mientras esta abierta: FPTP parcial
        List<FPTPResult> jungle = voteServiceWithAdminServiceOpened.provinceResults(Province.JUNGLE)
                .getWhileOpenResults().getSortedResultsList();
        assertEquals(2, jungle.size());
        assertResult(Party.LYNX, 50.0, jungle.get(0));
        assertResult(Party.TIGER, 50.0, jungle.get(1));
    }

    @Test(timeout = 10000)
    public void finalResults() throws RemoteException {
        voteServiceWithAdminServiceOpened.vote(vote1);
        voteServiceWithAdminServiceOpened.vote(vote2);
        voteServiceWithAdminServiceOpened.vote(vote3);
        adminServiceOpened.close();

        // STAR nacional: TIGER 7, LEOPARD 4, LYNX 2, OWL 2, BUFFALO 1. Segunda vuelta TIGER-LEOPARD: 2 a 1
        STARResults star = voteServiceWithAdminServiceOpened.nationalResults().getWhenFinishedResults();
        List<STARFirstRoundResult> firstRound = star.getFirstRound().getResults();
        assertEquals(5, firstRound.size());
        Party[] parties = {Party.TIGER, Party.LEOPARD, Party.LYNX, Party.OWL, Party.BUFFALO};
        long[] scores = {7, 4, 2, 2, 1};
        for (int i = 0; i < parties.length; i++) {
            assertEquals(parties[i], firstRound.get(i).getParty());
            assertEquals(scores[i], firstRound.get(i).getScore());
        }
        List<STARSecondRoundResult> secondRound = star.getSecondRound().getResults();
        assertEquals(2, secondRound.size());
        assertEquals(Party.TIGER, secondRound.get(0).getParty());
        assertEquals(200.0 / 3, secondRound.get(0).getPercentage(), DELTA);
        assertEquals(Party.LEOPARD, secondRound.get(1).getParty());
        assertEquals(100.0 / 3, secondRound.get(1).getPercentage(), DELTA);
        assertEquals(Party.TIGER, star.getWinner());

        // SPAV en JUNGLE: los dos votos aprueban a LEOPARD, LYNX y TIGER
        SPAVResults jungle = voteServiceWithAdminServiceOpened.provinceResults(Province.JUNGLE).getWhenFinishedResults();
        assertEquals(Collections.singletonList(Party.LEOPARD), jungle.getRound(1).getWinners());
        assertEquals(Arrays.asList(Party.LEOPARD, Party.LYNX), jungle.getRound(2).getWinners());
        assertEquals(Arrays.asList(Party.LEOPARD, Party.LYNX, Party.TIGER), jungle.getRound(3).getWinners());
        List<SPAVResult> thirdRound = jungle.getRound(3).getResultList();
        assertEquals(1, thirdRound.size());
        assertEquals(2.0 / 3, thirdRound.get(0).getApprovalScore(), DELTA);

        // FPTP final por mesa
        List<FPTPResult> table = voteServiceWithAdminServiceOpened.pollingStationResults(new PollingStation(1000))
                .getWhenFinishedResults().getSortedResultsList();
        assertEquals(2, table.size());
        assertResult(Party.BUFFALO, 50.0, table.get(0));
        assertTrue(voteServiceWithAdminServiceOpened.pollingStationResults(new PollingStation(9999))
                .getWhenFinishedResults().getSortedResultsList().isEmpty());
    }

    @Test(timeout = 10000)
    public void provinceWithoutVotesDoesNotBlockLaterQueries() throws RemoteException {
        voteServiceWithAdminServiceOpened.vote(vote1);
        adminServiceOpened.close();

        SPAVResults tundra = voteServiceWithAdminServiceOpened.provinceResults(Province.TUNDRA).getWhenFinishedResults();
        for (int round = 1; round <= SPAVResults.TOTAL_ROUNDS; round++) {
            SPAVRoundResult result = tundra.getRound(round);
            assertTrue(result.getResultList().isEmpty());
            assertTrue(result.getWinners().isEmpty());
        }
        // Las demas consultas siguen respondiendo (antes quedaban esperando un lock que nunca se liberaba)
        assertNotNull(voteServiceWithAdminServiceOpened.provinceResults(Province.TUNDRA).getWhenFinishedResults());
        SPAVResults jungle = voteServiceWithAdminServiceOpened.provinceResults(Province.JUNGLE).getWhenFinishedResults();
        assertEquals(3, jungle.getRound(3).getWinners().size());
    }

    @Test(timeout = 10000)
    public void electionWithoutVotes() throws RemoteException {
        adminServiceOpened.close();

        STARResults star = voteServiceWithAdminServiceOpened.nationalResults().getWhenFinishedResults();
        assertTrue(star.getFirstRound().getResults().isEmpty());
        assertTrue(star.getSecondRound().getResults().isEmpty());
        assertNull(star.getWinner());
    }

    @Test(timeout = 10000)
    public void invalidVoteIsRejectedAndElectionCanStillClose() throws RemoteException {
        List<Vote> invalidVotes = Arrays.asList(
                null,
                new Vote(null, Province.JUNGLE, Collections.singletonMap(Party.TIGER, 1), Party.TIGER),
                new Vote(new PollingStation(1000), null, Collections.singletonMap(Party.TIGER, 1), Party.TIGER),
                new Vote(new PollingStation(1000), Province.JUNGLE, null, Party.TIGER),
                new Vote(new PollingStation(1000), Province.JUNGLE, Collections.singletonMap(Party.TIGER, 1), null),
                new Vote(new PollingStation(1000), Province.JUNGLE, Collections.singletonMap(Party.TIGER, -1),
                        Party.TIGER),
                new Vote(new PollingStation(1000), Province.JUNGLE, Collections.singletonMap(Party.TIGER, null),
                        Party.TIGER));
        for (Vote vote : invalidVotes) {
            try {
                voteServiceWithAdminServiceOpened.vote(vote);
                fail("An invalid vote should be rejected");
            } catch (IllegalArgumentException expected) {
                // ok
            }
        }

        // El cierre no queda esperando a un voto a medias, y no se conto nada
        adminServiceOpened.close();
        assertEquals(ElectionStatus.FINISHED, adminServiceOpened.getElectionStatus());
        assertTrue(voteServiceWithAdminServiceOpened.nationalResults().getWhenFinishedResults()
                .getFirstRound().getResults().isEmpty());
    }

    @Test(timeout = 60000)
    public void everyAcceptedVoteIsCountedWhenClosingDuringVotes() throws Exception {
        final int threads = 8;
        final int votesPerThread = 5000;
        final Vote vote = new Vote(new PollingStation(5000), Province.SAVANNAH,
                Collections.singletonMap(Party.TURTLE, 1), Party.TURTLE);
        AtomicInteger accepted = new AtomicInteger();
        AtomicInteger rejected = new AtomicInteger();

        ExecutorService executor = Executors.newFixedThreadPool(threads);
        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            futures.add(executor.submit(() -> {
                for (int j = 0; j < votesPerThread; j++) {
                    try {
                        voteServiceWithAdminServiceOpened.vote(vote);
                        accepted.incrementAndGet();
                    } catch (ElectionFinishedException e) {
                        rejected.incrementAndGet();
                    }
                }
                return null;
            }));
        }
        while (accepted.get() < 1000) Thread.sleep(1);
        adminServiceOpened.close();
        for (Future<?> future : futures) future.get();
        executor.shutdown();

        assertEquals(threads * votesPerThread, accepted.get() + rejected.get());
        // Cada voto aceptado suma 1 punto STAR a TURTLE: ninguno se perdio al cerrar
        STARResults star = voteServiceWithAdminServiceOpened.nationalResults().getWhenFinishedResults();
        long counted = star.getFirstRound().getResults().isEmpty() ? 0 : star.getFirstRound().getResults().get(0).getScore();
        assertEquals(accepted.get(), counted);
    }

    private static void assertResult(Party party, double percentage, FPTPResult result) {
        assertEquals(party, result.getParty());
        assertEquals(percentage, result.getPercentage(), DELTA);
    }
}
