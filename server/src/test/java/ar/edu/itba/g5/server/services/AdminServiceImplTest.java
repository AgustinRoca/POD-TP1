package ar.edu.itba.g5.server.services;

import exceptions.ElectionFinishedException;
import exceptions.ElectionNotStartedException;
import models.ElectionStatus;
import org.junit.Before;
import org.junit.Test;

import java.rmi.RemoteException;
import java.util.concurrent.Phaser;

import static org.junit.Assert.*;

public class AdminServiceImplTest {
    private AdminServiceImpl adminService;
    private AdminServiceImpl adminServiceOpened;
    private AdminServiceImpl adminServiceClosed;

    @Before
    public void initialize() throws RemoteException {
        adminService = new AdminServiceImpl();
        adminServiceOpened = new AdminServiceImpl();
        adminServiceOpened.open();
        adminServiceClosed = new AdminServiceImpl();
        adminServiceClosed.open();
        adminServiceClosed.close();
    }

    @Test
    public void openElectionSuccessfully() throws RemoteException {
        assertEquals(ElectionStatus.UNINITIALIZED, adminService.getState());
        adminService.open();
        assertEquals(ElectionStatus.OPEN, adminService.getState());

        // Abrir dos veces no es un error
        adminServiceOpened.open();
        assertEquals(ElectionStatus.OPEN, adminServiceOpened.getState());
    }

    @Test
    public void openElectionFailAlreadyFinished() throws RemoteException {
        try {
            adminServiceClosed.open();
            fail("Opening a finished election should fail");
        } catch (ElectionFinishedException e) {
            assertEquals(ElectionStatus.FINISHED, adminServiceClosed.getState());
        }
    }

    @Test
    public void closeElectionSuccessfully() throws RemoteException {
        adminServiceOpened.close();
        assertEquals(ElectionStatus.FINISHED, adminServiceOpened.getState());
        assertTrue(adminServiceOpened.closing());

        // Cerrar dos veces no es un error
        adminServiceClosed.close();
        assertEquals(ElectionStatus.FINISHED, adminServiceClosed.getState());
    }

    @Test
    public void closeElectionFailNotStarted() throws RemoteException {
        try {
            adminService.close();
            fail("Closing an election that never opened should fail");
        } catch (ElectionNotStartedException e) {
            assertEquals(ElectionStatus.UNINITIALIZED, adminService.getState());
            assertFalse(adminService.closing());
        }
    }

    @Test(timeout = 10000)
    public void closeWaitsForVotesInProgress() throws Exception {
        Phaser phaser = adminServiceOpened.getElectionPhaser();
        phaser.register(); // Un voto que se esta registrando

        Thread closer = new Thread(() -> {
            try {
                adminServiceOpened.close();
            } catch (RemoteException e) {
                throw new RuntimeException(e);
            }
        });
        closer.start();

        while (!adminServiceOpened.closing()) Thread.sleep(10);
        Thread.sleep(200);
        // El cierre espera a que el voto termine
        assertTrue(closer.isAlive());
        assertEquals(ElectionStatus.OPEN, adminServiceOpened.getState());

        phaser.arriveAndDeregister();
        closer.join();
        assertEquals(ElectionStatus.FINISHED, adminServiceOpened.getState());
    }
}
