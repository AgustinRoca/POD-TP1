package ar.edu.itba.g5.server.vote;

import models.Party;
import models.vote.fptp.FPTPResult;
import models.vote.fptp.FPTPResults;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;

public class FPTPVoting {
    private final Map<Party, Long> votes = new HashMap<>();
    private final Lock lock = new ReentrantLock();
    private long totalVotes = 0;

    public void registerVote(Party party) {
        this.lock.lock();
        try {
            this.votes.put(party, this.votes.getOrDefault(party, 0L) + 1);
            this.totalVotes += 1;
        } finally {
            this.lock.unlock();
        }
    }

    // Tengo que sincronizar porque puede llamarse mientras se registran votos
    public FPTPResults getResults() {
        // Bloqueo porque necesito un snapshot del mapa
        // y del counter
        Map<Party, Long> votes;
        long totalVotes;
        this.lock.lock();
        try {
            votes = new HashMap<>(this.votes);
            totalVotes = this.totalVotes;
        } finally {
            // Puedo iterar tranquilamente porque el snapshot ya lo tengo
            this.lock.unlock();
        }

        Collection<FPTPResult> results = new LinkedList<>();
        for (Party party : votes.keySet()) {
            // Porcentaje (0 a 100), que es lo que imprime el cliente con "%.2f%%"
            results.add(new FPTPResult(party, 100.0 * votes.get(party) / totalVotes));
        }

        return new FPTPResults(results);
    }
}
