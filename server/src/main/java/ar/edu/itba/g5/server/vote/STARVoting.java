package ar.edu.itba.g5.server.vote;

import models.Party;
import models.vote.star.*;

import java.util.*;

public class STARVoting {
    private final Collection<Map<Party, Integer>> votes = new LinkedList<>();

    public synchronized void registerVote(final Map<Party, Integer> vote) {
        this.votes.add(vote);
    }

    // No hace falta sincronizar porque no puede llamarse mientras se registran votos
    public STARResults getResults() {
        STARFirstRound firstRound = this.firstRound();

        return new STARResults(firstRound, this.secondRound(firstRound));
    }

    // No hace falta sincronizar porque no puede llamarse mientras se registran votos
    private STARFirstRound firstRound() {
        Map<Party, Long> count = new HashMap<>();

        for (Map<Party, Integer> vote : this.votes) {
            for (Party party : vote.keySet()) {
                count.put(party, count.getOrDefault(party, 0L) + vote.get(party));
            }
        }

        List<STARFirstRoundResult> results = new LinkedList<>();
        for (Party party : count.keySet()) {
            results.add(new STARFirstRoundResult(party, count.get(party)));
        }

        return new STARFirstRound(results);
    }

    // No hace falta sincronizar porque no puede llamarse mientras se registran votos
    private STARSecondRound secondRound(STARFirstRound firstRound) {
        List<Party> top2 = firstRound.getTop2();
        List<STARSecondRoundResult> results = new LinkedList<>();
        // Sin votos no hay segunda vuelta
        if (top2.isEmpty()) return new STARSecondRound(results);

        // Con un solo partido puntuado, ese partido va solo a la segunda vuelta
        Party winnerA = top2.get(0);
        Party winnerB = top2.size() > 1 ? top2.get(1) : null;
        long totalVotes = 0;
        long totalA = 0;
        long totalB = 0;

        for (Map<Party, Integer> vote : this.votes) {
            int scoreForA = vote.getOrDefault(winnerA, 0);
            int scoreForB = winnerB == null ? 0 : vote.getOrDefault(winnerB, 0);
            if (scoreForA > scoreForB) {
                totalA++;
                totalVotes++;
            } else if (scoreForB > scoreForA) {
                totalB++;
                totalVotes++;
            }
        }

        results.add(new STARSecondRoundResult(winnerA, percentage(totalA, totalVotes)));
        if (winnerB != null) results.add(new STARSecondRoundResult(winnerB, percentage(totalB, totalVotes)));

        return new STARSecondRound(results);
    }

    // Porcentaje (0 a 100) entre los votos que prefieren a un finalista sobre el otro; 0 si no hay ninguno
    private static double percentage(long votes, long totalVotes) {
        return totalVotes == 0 ? 0 : 100.0 * votes / totalVotes;
    }
}
