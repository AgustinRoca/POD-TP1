package ar.edu.itba.g5.server.services;

import exceptions.ElectionFinishedException;
import exceptions.ElectionStartedException;
import models.ElectionStatus;
import models.Party;
import models.PollingStation;
import models.Province;
import models.Vote;
import org.junit.Before;
import org.junit.Test;
import service.FiscalVoteCallback;

import java.rmi.ConnectException;
import java.rmi.RemoteException;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

// Los avisos pasan por un bus estatico compartido entre tests: cada test usa sus propias mesas
public class FiscalServiceImplTest {
    private AdminServiceImpl adminService;
    private AdminServiceImpl adminServiceOpened;
    private AdminServiceImpl adminServiceClosed;
    private FiscalServiceImpl fiscalService;
    private FiscalServiceImpl fiscalServiceWithAdminServiceOpened;
    private FiscalServiceImpl fiscalServiceWithAdminServiceClosed;
    private VoteServiceImpl voteService;
    private static final PollingStation pollingStation = new PollingStation(1000);

    @Before
    public void initializer() throws RemoteException {
        adminService = new AdminServiceImpl();
        fiscalService = new FiscalServiceImpl(adminService);
        voteService = new VoteServiceImpl(adminService);
        adminServiceOpened = new AdminServiceImpl();
        adminServiceOpened.open();
        fiscalServiceWithAdminServiceOpened = new FiscalServiceImpl(adminServiceOpened);
        adminServiceClosed = new AdminServiceImpl();
        adminServiceClosed.open();
        adminServiceClosed.close();
        fiscalServiceWithAdminServiceClosed = new FiscalServiceImpl(adminServiceClosed);
    }

    @Test
    public void fiscalRegistrationFailedElectionAlreadyStarted() throws RemoteException {
        try {
            fiscalServiceWithAdminServiceOpened.registerFiscal(pollingStation, Party.BUFFALO, new CountingCallback());
            fail("Registering a fiscal after the election opened should fail");
        } catch (ElectionStartedException e) {
            assertEquals(ElectionStatus.OPEN, adminServiceOpened.getElectionStatus());
        }
    }

    @Test
    public void fiscalRegistrationFailedElectionAlreadyFinished() throws RemoteException {
        try {
            fiscalServiceWithAdminServiceClosed.registerFiscal(pollingStation, Party.BUFFALO, new CountingCallback());
            fail("Registering a fiscal after the election finished should fail");
        } catch (ElectionFinishedException e) {
            assertEquals(ElectionStatus.FINISHED, adminServiceClosed.getElectionStatus());
        }
    }

    @Test(timeout = 10000)
    public void fiscalIsNotifiedOfVotesForItsPartyAtItsTable() throws Exception {
        CountingCallback fiscal = new CountingCallback();
        fiscalService.registerFiscal(new PollingStation(2001), Party.TIGER, fiscal);
        adminService.open();

        voteService.vote(vote(2001, Party.TIGER));
        voteService.vote(vote(2001, Party.LYNX));
        voteService.vote(vote(2002, Party.TIGER));
        voteService.vote(vote(2001, Party.TIGER));

        fiscal.awaitCalls(2);
        Thread.sleep(300); // No llegan avisos de mas
        assertEquals(2, fiscal.calls.get());
    }

    @Test(timeout = 10000)
    public void unreachableFiscalIsNoLongerNotified() throws Exception {
        CountingCallback deadFiscal = new CountingCallback(true);
        CountingCallback liveFiscal = new CountingCallback();
        fiscalService.registerFiscal(new PollingStation(2003), Party.OWL, deadFiscal);
        fiscalService.registerFiscal(new PollingStation(2003), Party.OWL, liveFiscal);
        adminService.open();

        voteService.vote(vote(2003, Party.OWL));
        deadFiscal.awaitCalls(1);
        liveFiscal.awaitCalls(1);
        Thread.sleep(300); // El servidor lo saca del bus despues del primer error

        voteService.vote(vote(2003, Party.OWL));
        voteService.vote(vote(2003, Party.OWL));
        liveFiscal.awaitCalls(3);
        Thread.sleep(300);
        assertEquals(1, deadFiscal.calls.get());
        assertEquals(3, liveFiscal.calls.get());
    }

    private static Vote vote(int table, Party party) {
        return new Vote(new PollingStation(table), Province.JUNGLE, Collections.singletonMap(party, 5), party);
    }

    private static class CountingCallback implements FiscalVoteCallback {
        private final boolean unreachable;
        private final AtomicInteger calls = new AtomicInteger();

        CountingCallback() {
            this(false);
        }

        // unreachable: se comporta como el callback de un cliente que ya no esta
        CountingCallback(boolean unreachable) {
            this.unreachable = unreachable;
        }

        @Override
        public void voteMade() throws RemoteException {
            this.calls.incrementAndGet();
            if (this.unreachable) throw new ConnectException("Connection refused");
        }

        void awaitCalls(int expected) throws InterruptedException {
            while (this.calls.get() < expected) Thread.sleep(10);
        }
    }
}
