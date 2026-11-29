package nl.poldersmp.core.protection;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

class ProtectionCoverageTest {
  @Test
  void teamPolicyCannotBypassRegionProtection() {
    assertFalse(ProtectionCoverage.complete(List.of("WorldGuard"), List.of(Set.of())));
    assertTrue(
        ProtectionCoverage.complete(
            List.of("WorldGuard"), List.of(Set.of("worldguard"), Set.of())));
    assertFalse(
        ProtectionCoverage.complete(List.of("WorldGuard", "Towny"), List.of(Set.of("WorldGuard"))));
    assertTrue(ProtectionCoverage.complete(List.of(), List.of()));
  }
}
