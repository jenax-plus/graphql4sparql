package org.aksw.graphql4sparql.util;

import org.apache.jena.atlas.web.TypedInputStream;
import org.apache.jena.riot.system.streammgr.StreamManager;

/**
 * Compatibility utilities for {@link StreamManager} across Jena 6.x versions.
 * <p>
 * Rationale: the plugin jar is loaded into a Fuseki installation, so at runtime it sees whichever
 * Jena version that installation ships — not necessarily the one this code was compiled against.
 * </p>
 * <p>
 * History of the API (verified via javap on jena-arq 6.0.0 .. 6.3.0):
 * </p>
 * <ul>
 * <li>Jena &lt;= 6.2: {@code StreamManager.open(String)} exists, returns null if not found.</li>
 * <li>Jena &gt;= 6.3: {@code open} was removed and split into {@code openEx} (throws) and
 * {@code openOrNull} (returns null).</li>
 * </ul>
 * <p>
 * Calling any of these directly is therefore either source- or binary-incompatible with some part
 * of the 6.x range. Instead we compose the primitives that are stable (identical signatures)
 * across all of them — {@code mapURI} and {@code openNoMapOrNull} — which is exactly the body
 * both {@code open} (old) and {@code openOrNull} (new) use internally:
 * </p>
 * <pre>
 * String uri = mapURI(filenameOrURI);
 * return openNoMapOrNull(uri);
 * </pre>
 */
public class StreamManagerUtils {
    private StreamManagerUtils() {
    }

    /**
     * Open a file or URI using the locators of the given stream manager.
     * Returns null if not found — same semantics as the removed {@code StreamManager.open}
     * (Jena &lt;= 6.2) and the current {@code StreamManager.openOrNull} (Jena &gt;= 6.3).
     *
     * @param streamMgr The stream manager to use, e.g. from {@code StreamManager.get()}.
     * @param filenameOrURI The file name or URI to open. Location mapping is applied.
     * @return The input stream, or null if the resource was not found.
     */
    public static TypedInputStream open(StreamManager streamMgr, String filenameOrURI) {
        String uri = streamMgr.mapURI(filenameOrURI);
        return streamMgr.openNoMapOrNull(uri);
    }
}

