#!/usr/bin/env python3
"""Computes what the TP1 clients should print and write for a votes CSV, independently of the Java code.

Usage: expected.py VOTES_CSV OUT_DIR

Writes OUT_DIR/queries/<name>.csv for every query run.sh makes (open-* while the election is open, after all
the votes; closed-* after closing), OUT_DIR/votes.txt with the number of votes and OUT_DIR/notices.txt with
the number of notices the fiscal of TIGER at table 1001 should get.

The files are written like the client writes them: opencsv quotes every field and separates them with ';',
and Java's "%.2f" rounds half up from the shortest decimal form of the double.
"""
import os
import sys
from decimal import ROUND_HALF_UP, Decimal
from fractions import Fraction

PROVINCES = ['JUNGLE', 'SAVANNAH', 'TUNDRA']
TABLES = ['1001', '9999']  # one with votes, one without
FISCAL = ('1001', 'TIGER')
SPAV_ROUNDS = 3


def java_2f(x):
    return str(Decimal(repr(x)).quantize(Decimal('0.01'), rounding=ROUND_HALF_UP))


def row(*fields):
    return ';'.join('"%s"' % f for f in fields) + '\n'


def read_votes(path):
    votes = []
    with open(path, encoding='ascii') as f:
        for line in f:
            line = line.strip()
            if not line:
                continue
            table, province, scored, fptp = line.split(';')
            scores = {}
            for item in filter(None, scored.split(',')):
                party, score = item.split('|')
                scores[party] = int(score)
            votes.append({'table': table, 'province': province, 'scores': scores, 'fptp': fptp})
    return votes


def fptp(votes):
    counts = {}
    for vote in votes:
        counts[vote['fptp']] = counts.get(vote['fptp'], 0) + 1
    out = row('Percentage', 'Party')
    for party, count in sorted(counts.items(), key=lambda pc: (-pc[1], pc[0])):
        out += row(java_2f(100.0 * count / len(votes)) + '%', party)
    return out


def star(votes):
    totals = {}
    for vote in votes:
        for party, score in vote['scores'].items():
            totals[party] = totals.get(party, 0) + score
    first = sorted(totals.items(), key=lambda ps: (-ps[1], ps[0]))
    out = row('Score', 'Party') + ''.join(row(score, party) for party, score in first)

    finalists = [party for party, _ in first[:2]]
    preferred = dict.fromkeys(finalists, 0)
    if finalists:
        a = finalists[0]
        b = finalists[1] if len(finalists) > 1 else None
        for vote in votes:
            score_a = vote['scores'].get(a, 0)
            score_b = vote['scores'].get(b, 0) if b else 0
            if score_a > score_b:
                preferred[a] += 1
            elif score_b > score_a:
                preferred[b] += 1
    total = sum(preferred.values())
    second = sorted(preferred.items(), key=lambda pc: (-pc[1], pc[0]))
    out += row('Percentage', 'Party')
    for party, count in second:
        out += row(java_2f(100.0 * count / total if total else 0.0) + '%', party)
    if second:
        out += row('Winner') + row(second[0][0])
    return out


def spav(votes):
    approvals = [{party for party, score in vote['scores'].items() if score > 0} for vote in votes]
    winners = []
    out = ''
    for round_number in range(1, SPAV_ROUNDS + 1):
        scores = {}
        for approved in approvals:
            weight = Fraction(1, 1 + len(approved & set(winners)))
            for party in approved - set(winners):
                scores[party] = scores.get(party, 0) + weight
        ranking = sorted(scores.items(), key=lambda ps: (-ps[1], ps[0]))
        out += row('Round %d' % round_number) + row('Approval', 'Party')
        out += ''.join(row(java_2f(float(score)), party) for party, score in ranking)
        if ranking:
            winners.append(ranking[0][0])
        if winners:
            out += row('Winners') + row(','.join(winners))
    return out


def main():
    votes_path, out_dir = sys.argv[1:]
    votes = read_votes(votes_path)
    queries = {'open-national': fptp(votes), 'closed-national': star(votes)}
    for province in PROVINCES:
        in_province = [v for v in votes if v['province'] == province]
        queries['open-' + province] = fptp(in_province)
        queries['closed-' + province] = spav(in_province)
    for table in TABLES:
        at_table = [v for v in votes if v['table'] == table]
        queries['open-table-' + table] = queries['closed-table-' + table] = fptp(at_table)

    os.makedirs(os.path.join(out_dir, 'queries'))
    for name, text in queries.items():
        with open(os.path.join(out_dir, 'queries', name + '.csv'), 'w', newline='') as f:
            f.write(text)
    with open(os.path.join(out_dir, 'votes.txt'), 'w') as f:
        f.write('%d\n' % len(votes))
    with open(os.path.join(out_dir, 'notices.txt'), 'w') as f:
        f.write('%d\n' % sum(1 for v in votes if (v['table'], v['fptp']) == FISCAL))


if __name__ == '__main__':
    main()
