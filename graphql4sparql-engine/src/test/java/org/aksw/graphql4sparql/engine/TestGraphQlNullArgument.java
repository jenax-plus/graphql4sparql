package org.aksw.graphql4sparql.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.google.gson.Gson;
import com.google.gson.JsonElement;

import org.aksw.graphql4sparql.engine.exec.api.low.GraphQlFieldExec;
import org.aksw.graphql4sparql.engine.exec.api.low.RdfGraphQlProcessorFactoryImpl;
import org.aksw.graphql4sparql.engine.gon.model.GonProviderGson;
import org.aksw.graphql4sparql.engine.io.GraphQlIoBridge;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFParser;
import org.apache.jena.sparql.core.DatasetGraph;
import org.apache.jena.sparql.exec.QueryExec;

/**
 * Regression tests for issue #1 ("Unexpected NPE").
 *
 * <p>Passing an explicit GraphQL {@code null} as an argument value (e.g. {@code id: null})
 * used to cause a NullPointerException when the @filter directive's {@code when:}/{@code by:}
 * expressions referenced that argument, because GraphQlUtils.toNodeValue() returns null for
 * values without a Jena representation and the result was chained with .asNode() unchecked.
 *
 * <p>An explicit null argument is now treated like a missing argument: the variable stays
 * unbound, so e.g. {@code bound(?id)} evaluates to false and the filter is skipped.
 */
public class TestGraphQlNullArgument {
    public static DatasetGraph testDsg;

    @BeforeAll
    public static void tearUp() {
        // Single subject so that "filter skipped" yields exactly one deterministic result row.
        testDsg = RDFParser.fromString(
            """
            PREFIX : <http://www.example.org/>
            :Solo a :AiAgent ; :label "Solo" .
            """, Lang.TRIG)
        .toDatasetGraph();
    }

    @AfterAll
    public static void tearDown() {
        testDsg = null;
    }

    /**
     * The shape reported in issue #1: an explicit null argument value referenced by a
     * {@code when:}/{@code by:} filter. Before the fix this threw
     * <pre>
     * NullPointerException: Cannot invoke "org.apache.jena.sparql.expr.NodeValue.asNode()"
     *   because the return value of "...GraphQlUtils.toNodeValue(...)" is null
     * </pre>
     * After the fix, {@code bound(?id)} is false for the unbound argument, so the filter is
     * skipped and the plain pattern result is returned.
     */
    @Test
    public void testIssueShapeExplicitNullArgument() {
        GraphQlTestUtils.doAssertJson(testDsg,
            """
            {
              match(id: null)
                         @one @pattern(of: "SELECT DISTINCT ?s { ?s ?p ?o }", from: "s", to: "s")
                         @filter(when: "bound(?id)", by: "?s = IRI('http://www.example.org/' + ?id)")
                         @prefix(name: "", iri: "http://www.example.org/")
              {
                id @to
                label @one @rdf(iri: ":label")
              }
            }
            """,
            """
            { "match": {"id": "http://www.example.org/Solo", "label": "Solo" } }
            """
        );
    }

    /**
     * The second conversion site: a variable mentioned in the {@code by:} expression that
     * matches an explicit-null argument (no {@code when:} guard, so the filter is applied).
     * Before the fix this threw the same NPE. After the fix the null argument contributes no
     * binding - exactly like a missing argument - so the generated filter references an
     * unbound variable ({@code FILTER(?field1_s = IRI(?state_1_uri))}), no row can match and
     * the field is reported as {@code null}. Graceful, without an exception.
     */
    @Test
    public void testExplicitNullArgumentInByExpression() {
        List<JsonElement> items = new ArrayList<>();
        try (GraphQlFieldExec<String> qe = RdfGraphQlProcessorFactoryImpl.forJson().newBuilder()
                .document(
                    """
                    {
                      match(uri: null)
                                 @one @pattern(of: "SELECT DISTINCT ?s { ?s ?p ?o }", from: "s", to: "s")
                                 @filter(this: "s", by: "?s = IRI(?uri)")
                                 @prefix(name: "", iri: "http://www.example.org/")
                      {
                        id @to
                        label @one @rdf(iri: ":label")
                      }
                    }
                    """)
                .build()
                .newExecBuilder()
                .service(() -> QueryExec.dataset(testDsg))
                .build()) {

            Iterator<JsonElement> it = qe.asIterator(GraphQlIoBridge.bridgeToJsonInMemory(GonProviderGson.of()));
            while (it.hasNext()) {
                items.add(it.next());
            }
        }
        // Reaching this point at all proves no NPE was thrown. The single item with a null
        // field value is the observed graceful outcome: the filter on the unbound variable
        // can never produce a match.
        JsonElement expected = new Gson().fromJson("""
            [ { "match": null } ]
            """, JsonElement.class);
        assertEquals(1, items.size(), "Expected exactly one item, got: " + items);
        assertEquals(expected.getAsJsonArray().get(0), items.get(0));
    }
}
