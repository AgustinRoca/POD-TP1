package ar.edu.itba.g5.server.vote;

import models.Party;
import models.vote.spav.SPAVRoundResult;

import java.util.*;

public class SPAVVoting {
    private final Collection<Map<Party, Boolean>> votes = new LinkedList<>();

    public synchronized void registerVote(final Map<Party, Boolean> vote) {
        this.votes.add(vote);
    }

    // No hace falta sincronizar porque no puede llamarse mientras se registran votos
    public SPAVRoundResult nextRound(final List<Party> previousWinners) {
        // Cada voto suma 1/n, con n = 1 + ganadores previos que aprueba. Se suma en enteros, contando
        // en unidades de 1/denominator (multiplo de todos los n posibles), para que el resultado no
        // dependa del orden en que llegaron los votos y los empates sean exactos
        long denominator = 1;
        for (int n = 2; n <= previousWinners.size() + 1; n++) {
            denominator = lcm(denominator, n);
        }

        Map<Party, Long> roundScores = new HashMap<>();
        for (Map<Party, Boolean> vote : this.votes) {
            int n = 1;
            for (Party party : previousWinners) {
                if (vote.getOrDefault(party, false)) {
                    n++;
                }
            }

            for (Map.Entry<Party, Boolean> approval : vote.entrySet()) {
                Party party = approval.getKey();
                // Solo cuentan los partidos aprobados (puntaje mayor a 0)
                if (approval.getValue() && !previousWinners.contains(party)) {
                    roundScores.put(party, roundScores.getOrDefault(party, 0L) + denominator / n);
                }
            }
        }

        Map<Party, Double> results = new HashMap<>();
        for (Map.Entry<Party, Long> score : roundScores.entrySet()) {
            results.put(score.getKey(), (double) score.getValue() / denominator);
        }
        return new SPAVRoundResult(results, previousWinners);
    }

    private static long lcm(long a, long b) {
        long x = a, y = b;
        while (y != 0) {
            long t = x % y;
            x = y;
            y = t;
        }
        return a / x * b;
    }
}
