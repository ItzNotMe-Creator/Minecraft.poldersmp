package nl.poldersmp.core.protection;

import java.util.*;

/** A team policy must never count as an adapter for an unrelated land-claim plugin. */
public final class ProtectionCoverage {
  private ProtectionCoverage() {}

  public static boolean complete(Collection<String> installed, Collection<Set<String>> covered) {
    Set<String> supported = new HashSet<>();
    covered.forEach(s -> s.forEach(n -> supported.add(n.toLowerCase(Locale.ROOT))));
    return installed.stream().allMatch(n -> supported.contains(n.toLowerCase(Locale.ROOT)));
  }
}
