package com.frc.multimedia.connection

import org.junit.Assert.assertEquals
import org.junit.Test

class TrustedRemoteTest {
    @Test
    fun elPrimerRemotoQuedaVinculado() {
        assertEquals(RemoteDecision.TRUST_NEW, decideRemote(null, "AA:BB:CC:DD:EE:01"))
    }

    @Test
    fun elRemotoVinculadoSeAceptaSinImportarMayusculas() {
        assertEquals(RemoteDecision.ACCEPT, decideRemote("AA:BB:CC:DD:EE:01", "aa:bb:cc:dd:ee:01"))
    }

    @Test
    fun otroRemotoSeRechaza() {
        assertEquals(RemoteDecision.REJECT, decideRemote("AA:BB:CC:DD:EE:01", "AA:BB:CC:DD:EE:02"))
    }

    @Test
    fun sinDireccionSeAcepta() {
        assertEquals(RemoteDecision.ACCEPT, decideRemote("AA:BB:CC:DD:EE:01", null))
        assertEquals(RemoteDecision.ACCEPT, decideRemote(null, null))
    }
}
