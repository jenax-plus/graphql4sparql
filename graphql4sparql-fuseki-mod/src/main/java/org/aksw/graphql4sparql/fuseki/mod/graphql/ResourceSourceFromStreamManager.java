package org.aksw.graphql4sparql.fuseki.mod.graphql;

import java.io.IOException;

import org.aksw.graphql4sparql.util.StreamManagerUtils;
import org.apache.jena.atlas.web.TypedInputStream;
import org.apache.jena.riot.system.streammgr.StreamManager;

public class ResourceSourceFromStreamManager
    extends ResourceSourceBase
{
    protected String resourceName;

    public ResourceSourceFromStreamManager(String contentType, String resourceName) {
        super(contentType);
        this.resourceName = resourceName;
    }

    @Override
    public TypedInputStream open() throws IOException {
        StreamManager streamMgr = StreamManager.get();
        // Via StreamManagerUtils for Jena 6.x version compatibility: open() was removed in
        // favor of openEx()/openOrNull(), so we call the primitives stable across both.
        TypedInputStream base = StreamManagerUtils.open(streamMgr, resourceName);

        // Override the content type if set here
        TypedInputStream result = contentType == null
            ? base
            // Note: Base's input stream is not unwrapped in order to not leave base open.
            : new TypedInputStream(base, this.contentType);

        return result;
    }
}
