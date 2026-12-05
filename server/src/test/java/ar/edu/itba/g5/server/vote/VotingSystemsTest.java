package ar.edu.itba.g5.server.vote;

import models.Party;
import models.PollingStation;
import models.Province;
import models.Vote;
import models.vote.fptp.FPTPResult;
import models.vote.spav.SPAVResult;
import models.vote.spav.SPAVRoundResult;
import models.vote.star.STARFirstRoundResult;
import models.vote.star.STARResults;
import models.vote.star.STARSecondRoundResult;
import org.junit.Test;

import java.util.*;

import static org.junit.Assert.*;

public class VotingSystemsTest {
    private static final double DELTA = 1e-9;

    @Test
    public void fptpPercentagesSortedWithTiesInAlphabeticalOrder() {
        FPTPVoting fptp = new FPTPVoting();
        for (Party party : Arrays.asList(Party.TIGER, Party.TIGER, Party.LYNX, Party.BUFFALO)) {
            fptp.registerVote(party);
        }

        List<FPTPResult> results = fptp.getResults().getSortedResultsList();
        assertEquals(3, results.size());
        assertEquals(Party.TIGER, results.get(0).getParty());
        assertEquals(50.0, results.get(0).getPercentage(), DELTA);
        assertEquals(Party.BUFFALO, results.get(1).getParty());
        assertEquals(25.0, results.get(1).getPercentage(), DELTA);
        assertEquals(Party.LYNX, results.get(2).getParty());
        assertEquals(25.0, results.get(2).getPercentage(), DELTA);
    }

    @Test
    public void fptpWithoutVotes() {
        assertTrue(new FPTPVoting().getResults().getSortedResultsList().isEmpty());
    }

    @Test
    public void spavReweightsApprovalsOfPreviousWinners() {
        SPAVVoting spav = new SPAVVoting();
        spav.registerVote(approvals(Party.BUFFALO, Party.JACKALOPE));
        spav.registerVote(approvals(Party.BUFFALO));
        spav.registerVote(approvals(Party.JACKALOPE, Party.LEOPARD));
        spav.registerVote(approvals(Party.LEOPARD));

        // Empate triple en 2: gana el primero en orden alfabetico
        SPAVRoundResult first = spav.nextRound(Collections.emptyList());
        assertScores(first, Party.BUFFALO, 2.0, Party.JACKALOPE, 2.0, Party.LEOPARD, 2.0);
        assertEquals(Collections.singletonList(Party.BUFFALO), first.getWinners());

        // El primer voto ya aprobaba a BUFFALO, asi que a JACKALOPE le suma 1/2
        SPAVRoundResult second = spav.nextRound(first.getWinners());
        assertScores(second, Party.LEOPARD, 2.0, Party.JACKALOPE, 1.5);
        assertEquals(Arrays.asList(Party.BUFFALO, Party.LEOPARD), second.getWinners());

        SPAVRoundResult third = spav.nextRound(second.getWinners());
        assertScores(third, Party.JACKALOPE, 1.0);
        assertEquals(Arrays.asList(Party.BUFFALO, Party.LEOPARD, Party.JACKALOPE), third.getWinners());
    }

    @Test
    public void spavIgnoresPartiesScoredZero() {
        Vote vote = new Vote(new PollingStation(1), Province.TUNDRA, scores(Party.TIGER, 0, Party.LYNX, 3), Party.LYNX);
        SPAVVoting spav = new SPAVVoting();
        spav.registerVote(vote.getSPAVVotes());

        assertScores(spav.nextRound(Collections.emptyList()), Party.LYNX, 1.0);
    }

    @Test
    public void spavExactTiesGoInAlphabeticalOrder() {
        // JACKALOPE: 6 votos que ya aprobaban a 2 ganadores (1/3 cada uno). OWL: 2 votos sin ganadores (1 cada uno).
        // Empatan en 2: sumando en punto flotante JACKALOPE daba 1.9999999999999998 y ganaba OWL
        SPAVVoting spav = new SPAVVoting();
        for (int i = 0; i < 6; i++) spav.registerVote(approvals(Party.JACKALOPE, Party.TIGER, Party.TURTLE));
        for (int i = 0; i < 2; i++) spav.registerVote(approvals(Party.OWL));

        SPAVRoundResult third = spav.nextRound(Arrays.asList(Party.TIGER, Party.TURTLE));
        assertScores(third, Party.JACKALOPE, 2.0, Party.OWL, 2.0);
        assertEquals(Arrays.asList(Party.TIGER, Party.TURTLE, Party.JACKALOPE), third.getWinners());
    }

    @Test
    public void spavWithFewerThanThreeApprovedParties() {
        SPAVVoting spav = new SPAVVoting();
        spav.registerVote(approvals(Party.OWL));

        SPAVRoundResult first = spav.nextRound(Collections.emptyList());
        SPAVRoundResult second = spav.nextRound(first.getWinners());
        SPAVRoundResult third = spav.nextRound(second.getWinners());
        assertTrue(second.getResultList().isEmpty());
        assertTrue(third.getResultList().isEmpty());
        assertEquals(Collections.singletonList(Party.OWL), third.getWinners());
    }

    @Test
    public void spavWithoutVotes() {
        SPAVRoundResult first = new SPAVVoting().nextRound(Collections.emptyList());
        assertTrue(first.getResultList().isEmpty());
        assertTrue(first.getWinners().isEmpty());
    }

    @Test
    public void starScoresThenRunoffBetweenTopTwo() {
        STARVoting star = new STARVoting();
        star.registerVote(scores(Party.TIGER, 5, Party.LYNX, 3));
        star.registerVote(scores(Party.LYNX, 5, Party.TIGER, 1));
        star.registerVote(scores(Party.LYNX, 4, Party.OWL, 5));
        STARResults results = star.getResults();

        List<STARFirstRoundResult> firstRound = results.getFirstRound().getResults();
        assertEquals(3, firstRound.size());
        assertEquals(Party.LYNX, firstRound.get(0).getParty());
        assertEquals(12, firstRound.get(0).getScore());
        assertEquals(Party.TIGER, firstRound.get(1).getParty());
        assertEquals(6, firstRound.get(1).getScore());
        assertEquals(Party.OWL, firstRound.get(2).getParty());
        assertEquals(5, firstRound.get(2).getScore());

        // LYNX contra TIGER: el primer voto prefiere a TIGER, los otros dos a LYNX
        List<STARSecondRoundResult> secondRound = results.getSecondRound().getResults();
        assertEquals(2, secondRound.size());
        assertEquals(Party.LYNX, secondRound.get(0).getParty());
        assertEquals(200.0 / 3, secondRound.get(0).getPercentage(), DELTA);
        assertEquals(Party.TIGER, secondRound.get(1).getParty());
        assertEquals(100.0 / 3, secondRound.get(1).getPercentage(), DELTA);
        assertEquals(Party.LYNX, results.getWinner());
    }

    @Test
    public void starRunoffWithoutPreferencesIsZeroNotNaN() {
        STARVoting star = new STARVoting();
        star.registerVote(scores(Party.TIGER, 3, Party.LYNX, 3));
        STARResults results = star.getResults();

        for (STARSecondRoundResult result : results.getSecondRound()) {
            assertEquals(0.0, result.getPercentage(), DELTA);
        }
        assertEquals(Party.LYNX, results.getWinner());
    }

    @Test
    public void starWithOneScoredParty() {
        STARVoting star = new STARVoting();
        star.registerVote(scores(Party.OWL, 4));
        star.registerVote(scores(Party.OWL, 2));
        STARResults results = star.getResults();

        List<STARSecondRoundResult> secondRound = results.getSecondRound().getResults();
        assertEquals(1, secondRound.size());
        assertEquals(100.0, secondRound.get(0).getPercentage(), DELTA);
        assertEquals(Party.OWL, results.getWinner());
    }

    @Test
    public void starWithoutVotes() {
        STARResults results = new STARVoting().getResults();
        assertTrue(results.getFirstRound().getResults().isEmpty());
        assertTrue(results.getSecondRound().getResults().isEmpty());
        assertNull(results.getWinner());
    }

    private static Map<Party, Boolean> approvals(Party... parties) {
        Map<Party, Boolean> approvals = new HashMap<>();
        for (Party party : parties) approvals.put(party, true);
        return approvals;
    }

    // scores(PARTIDO, puntaje, PARTIDO, puntaje, ...)
    private static Map<Party, Integer> scores(Object... partiesAndScores) {
        Map<Party, Integer> scores = new HashMap<>();
        for (int i = 0; i < partiesAndScores.length; i += 2) {
            scores.put((Party) partiesAndScores[i], (Integer) partiesAndScores[i + 1]);
        }
        return scores;
    }

    // assertScores(ronda, PARTIDO, puntaje, PARTIDO, puntaje, ...) en el orden esperado
    private static void assertScores(SPAVRoundResult round, Object... partiesAndScores) {
        List<SPAVResult> results = round.getResultList();
        assertEquals(partiesAndScores.length / 2, results.size());
        for (int i = 0; i < results.size(); i++) {
            assertEquals(partiesAndScores[2 * i], results.get(i).getParty());
            assertEquals((Double) partiesAndScores[2 * i + 1], results.get(i).getApprovalScore(), DELTA);
        }
    }
}
