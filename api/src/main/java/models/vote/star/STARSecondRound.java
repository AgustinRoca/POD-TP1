package models.vote.star;

import models.Party;

import java.io.Serializable;
import java.util.Iterator;
import java.util.LinkedList;
import java.util.List;

public class STARSecondRound implements Iterable<STARSecondRoundResult>, Serializable {

    private final List<STARSecondRoundResult> results = new LinkedList<>();

    /**
     * @param results los dos finalistas, o menos si no se puntuaron dos partidos
     */
    public STARSecondRound(List<STARSecondRoundResult> results) {
        this.results.addAll(results);
        this.results.sort(STARSecondRoundResult::compareTo);
    }

    public List<STARSecondRoundResult> getResults() {
        return new LinkedList<>(this.results);
    }

    /**
     * @return el ganador, o null si no hubo votos
     */
    public Party getWinner() {
        return this.results.isEmpty() ? null : this.results.get(0).getParty();
    }

    @Override
    public Iterator<STARSecondRoundResult> iterator() {
        return this.getResults().iterator();
    }
}