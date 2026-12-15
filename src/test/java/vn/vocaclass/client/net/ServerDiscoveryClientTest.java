package vn.vocaclass.client.net;

import org.junit.jupiter.api.Test;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ServerDiscoveryClientTest {
    @Test
    void onlyTargetsActiveLanAddressesAndNeverLoopbackOrGlobalBroadcast() throws Exception {
        List<java.net.InetAddress> targets = ServerDiscoveryClient.broadcastTargets();
        assertFalse(targets.stream().anyMatch(java.net.InetAddress::isLoopbackAddress));
        assertFalse(targets.stream().anyMatch(address -> address.getHostAddress().equals("255.255.255.255")));

        List<java.net.InetAddress> virtualAddresses = new ArrayList<>();
        Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
        while (interfaces.hasMoreElements()) {
            NetworkInterface network = interfaces.nextElement();
            if (!ServerDiscoveryClient.looksVirtualOrNonLan(network.getName() + " " + network.getDisplayName())) continue;
            for (var interfaceAddress : network.getInterfaceAddresses()) {
                if (interfaceAddress.getAddress() instanceof Inet4Address) virtualAddresses.add(interfaceAddress.getAddress());
                if (interfaceAddress.getBroadcast() instanceof Inet4Address) virtualAddresses.add(interfaceAddress.getBroadcast());
            }
        }
        for (var address : virtualAddresses)
            assertFalse(targets.contains(address), "virtual adapter address must not be probed: " + address);
    }

    @Test
    void recognizesVirtualAdaptersWithoutRejectingPhysicalWifiOrEthernet() {
        assertTrue(ServerDiscoveryClient.looksVirtualOrNonLan("VirtualBox Host-Only Ethernet Adapter"));
        assertTrue(ServerDiscoveryClient.looksVirtualOrNonLan("VMware Virtual Ethernet Adapter"));
        assertTrue(ServerDiscoveryClient.looksVirtualOrNonLan("Microsoft Wi-Fi Direct Virtual Adapter"));
        assertFalse(ServerDiscoveryClient.looksVirtualOrNonLan("Intel(R) Wi-Fi 6 AX201 160MHz"));
        assertFalse(ServerDiscoveryClient.looksVirtualOrNonLan("Realtek PCIe GbE Family Controller"));
    }

    @Test
    void groupsDifferentAddressesForOneServerButKeepsSeparateServerProcessesDistinct() throws Exception {
        String fingerprint = "a".repeat(64);
        InetAddress firstAddress = InetAddress.getByName("192.168.1.10");
        InetAddress secondAddress = InetAddress.getByName("192.168.1.11");
        var firstPath = new ServerDiscoveryClient.Candidate(firstAddress, 8888, 8443, "VOCACLASS-PC", fingerprint, "11111111-1111-1111-1111-111111111111");
        var sameServerOtherAddress = new ServerDiscoveryClient.Candidate(secondAddress, 8888, 8443, "VOCACLASS-PC", fingerprint, "11111111-1111-1111-1111-111111111111");
        var otherServer = new ServerDiscoveryClient.Candidate(secondAddress, 8888, 8443, "VOCACLASS-PC", fingerprint, "22222222-2222-2222-2222-222222222222");

        assertEquals(firstPath.identity(), sameServerOtherAddress.identity());
        assertNotEquals(firstPath.identity(), otherServer.identity());
    }
}
