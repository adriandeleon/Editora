package com.editora.ui;

import java.net.InetAddress;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * COLLAB-12: the invitation's address was the first site-local IPv4 address of any interface, often a container or VM
 * bridge (docker0, virbr0, vboxnet0) that nobody else can reach. The default route's address comes first now, then
 * an interface that is no bridge.
 */
class CollabInviteAddressTest {

    private static Map.Entry<String, InetAddress> nic(String name, String address) throws Exception {
        return Map.entry(name, InetAddress.getByName(address));
    }

    @Test
    void aBridgeIsPassedOverForTheRealNetwork() throws Exception {
        var nics = List.of(
                nic("docker0", "172.17.0.1"),
                nic("virbr0", "192.168.122.1"),
                nic("vboxnet0", "192.168.56.1"),
                nic("wlp2s0", "fe80::1"),
                nic("wlp2s0", "192.168.1.23"));
        assertEquals("192.168.1.23", CollabCoordinator.chooseInviteAddress(null, nics));
    }

    @Test
    void theDefaultRoutesAddressComesFirst() throws Exception {
        var nics = List.of(nic("eth0", "192.168.1.23"), nic("eth1", "10.0.0.7"));
        assertEquals("10.0.0.7", CollabCoordinator.chooseInviteAddress(InetAddress.getByName("10.0.0.7"), nics));
        // A public address (no NAT) is not what a LAN guest dials here: the interfaces decide.
        assertEquals("192.168.1.23", CollabCoordinator.chooseInviteAddress(InetAddress.getByName("203.0.113.9"), nics));
    }

    @Test
    void aBridgeIsStillBetterThanNothingAndNothingIsLoopback() throws Exception {
        assertEquals("172.17.0.1", CollabCoordinator.chooseInviteAddress(null, List.of(nic("docker0", "172.17.0.1"))));
        assertEquals("127.0.0.1", CollabCoordinator.chooseInviteAddress(null, List.of()));
    }
}
