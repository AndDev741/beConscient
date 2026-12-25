package org.beconscient.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import io.quarkus.test.junit.QuarkusTest;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * contract/openapi.json is the committed copy of the spec the code produces. The frontend's types are checked
 * against it, so it has to be the current one.
 */
@QuarkusTest
class OpenApiFileTest {

    private static final Path COMMITTED = Path.of("../contract/openapi.json");

    @Test
    void theCommittedSpecIsTheOneTheCodeProduces() throws Exception {
        ObjectMapper json = new ObjectMapper()
                .enable(SerializationFeature.INDENT_OUTPUT)
                .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS);
        JsonNode spec = json.readTree(given().queryParam("format", "json")
                .when().get("/q/openapi").then().statusCode(200).extract().asString());
        String generated = json.writeValueAsString(json.treeToValue(spec, Object.class)) + "\n";
        if (Boolean.getBoolean("openapi.write")) {
            Files.writeString(COMMITTED, generated);
        }
        assertEquals(generated, Files.readString(COMMITTED),
                "contract/openapi.json is stale. Run: ./mvnw test -Dtest=OpenApiFileTest -Dopenapi.write=true");
    }
}
