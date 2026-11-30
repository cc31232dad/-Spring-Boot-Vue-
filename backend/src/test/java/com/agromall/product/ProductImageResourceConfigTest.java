package com.agromall.product;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "agromall.jwt.secret=0123456789abcdef0123456789abcdef",
        "agromall.jwt.access-token-minutes=30"
})
class ProductImageResourceConfigTest {

    @Autowired
    private MockMvc mvc;

    @Value("${agromall.upload.product-dir:uploads/products}")
    private String productImageDirectory;
    private Path fixture;

    @AfterEach
    void cleanFixture() throws Exception {
        if (fixture != null) Files.deleteIfExists(fixture);
    }

    @Test
    void servesFilesFromConfiguredProductDirectory() throws Exception {
        Path root=Path.of(productImageDirectory).toAbsolutePath().normalize();
        Files.createDirectories(root);
        fixture=Files.createTempFile(root,"resource-fixture-",".txt");
        Files.writeString(fixture, "fixture");

        mvc.perform(get("/uploads/products/"+fixture.getFileName()))
                .andExpect(status().isOk());
    }

    @Test
    void doesNotServePathTraversalOutsideProductDirectory() throws Exception {
        mvc.perform(get("/uploads/products/../application.yml"))
                .andExpect(status().is4xxClientError());
    }
}
