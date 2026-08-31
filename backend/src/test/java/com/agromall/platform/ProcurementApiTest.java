package com.agromall.platform;

import com.agromall.auth.api.LoginRequest;
import com.agromall.common.api.ApiResponse;
import com.agromall.platform.api.CreateProcurementRequest;
import com.agromall.platform.domain.PlatformFundAccount;
import com.agromall.platform.domain.PlatformProcurement;
import com.agromall.platform.domain.ProcurementStatus;
import com.agromall.platform.infrastructure.PlatformFundAccountMapper;
import com.agromall.platform.infrastructure.PlatformProcurementMapper;
import com.agromall.product.domain.Product;
import com.agromall.product.domain.ProductStatus;
import com.agromall.product.infrastructure.ProductMapper;
import com.agromall.user.domain.Role;
import com.agromall.user.domain.User;
import com.agromall.user.infrastructure.RoleMapper;
import com.agromall.user.infrastructure.UserMapper;
import com.agromall.user.infrastructure.UserRoleMapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Comparator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = {
        "agromall.jwt.secret=0123456789abcdef0123456789abcdef",
        "agromall.jwt.access-token-minutes=30"
})
class ProcurementApiTest {

    private static final String PASSWORD = "Passw0rd!";

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserMapper userMapper;
    @Autowired private RoleMapper roleMapper;
    @Autowired private UserRoleMapper userRoleMapper;
    @Autowired private ProductMapper productMapper;
    @Autowired private PlatformProcurementMapper procurementMapper;
    @Autowired private PlatformFundAccountMapper fundAccountMapper;
    @Autowired private BCryptPasswordEncoder passwordEncoder;

    private User admin;
    private User farmer;
    private String adminToken;
    private String farmerToken;

    @BeforeEach
    void setUp() throws Exception {
        admin = createUserWithRole("procurement-admin", "13900000401", "ADMIN");
        farmer = createUserWithRole("procurement-farmer", "13900000402", "FARMER");
        adminToken = login("procurement-admin");
        farmerToken = login("procurement-farmer");
    }

    @Test
    void adminCanCreateListAndCancelProcurements() throws Exception {
        Product product = onSaleProduct("采购苹果", 40);

        long procurementId = createProcurement(product, 12, new BigDecimal("3.20"), "待采购苹果");

        mvc.perform(get("/api/admin/procurements")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].id").value((int) procurementId))
                .andExpect(jsonPath("$.data[0].status").value(ProcurementStatus.PENDING_FARMER.name()));

        mvc.perform(patch("/api/admin/procurements/{id}/cancel", procurementId)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value(ProcurementStatus.CANCELLED.name()));
    }

    @Test
    void farmerCanAcceptProcurementWhenStockAndFundsAreEnough() throws Exception {
        Product product = onSaleProduct("接受苹果", 50);
        fundAccountMapper.topUp(1L, new BigDecimal("500.00"));
        long procurementId = createProcurement(product, 10, new BigDecimal("12.50"), "接受后下单");

        mvc.perform(patch("/api/farmer/procurements/{id}/accept", procurementId)
                        .header("Authorization", bearer(farmerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value(ProcurementStatus.ACCEPTED.name()))
                .andExpect(jsonPath("$.data.totalAmount").value(125.0));

        Product updated = productMapper.selectById(product.getId());
        assertThat(updated.getStock()).isEqualTo(40);
    }

    @Test
    void acceptRejectsWhenStockIsInsufficient() throws Exception {
        Product product = onSaleProduct("库存苹果", 3);
        fundAccountMapper.topUp(1L, new BigDecimal("500.00"));
        long procurementId = createProcurement(product, 5, new BigDecimal("8.00"), "库存不足");

        mvc.perform(patch("/api/farmer/procurements/{id}/accept", procurementId)
                        .header("Authorization", bearer(farmerToken)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(1010));
    }

    @Test
    void acceptRejectsWhenFundsAreInsufficient() throws Exception {
        Product product = onSaleProduct("资金苹果", 10);
        long procurementId = createProcurement(product, 4, new BigDecimal("200.00"), "资金不足");

        mvc.perform(patch("/api/farmer/procurements/{id}/accept", procurementId)
                        .header("Authorization", bearer(farmerToken)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(1034));
    }

    @Test
    void acceptingTheSameProcurementTwiceIsRejected() throws Exception {
        Product product = onSaleProduct("重复苹果", 30);
        fundAccountMapper.topUp(1L, new BigDecimal("500.00"));
        long procurementId = createProcurement(product, 6, new BigDecimal("18.00"), "重复接受");

        mvc.perform(patch("/api/farmer/procurements/{id}/accept", procurementId)
                        .header("Authorization", bearer(farmerToken)))
                .andExpect(status().isOk());

        mvc.perform(patch("/api/farmer/procurements/{id}/accept", procurementId)
                        .header("Authorization", bearer(farmerToken)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(1035));
    }

    private long createProcurement(Product product, int quantity, BigDecimal unitPrice, String note) throws Exception {
        String body = """
                {
                  "farmerId": %d,
                  "sourceProductId": %d,
                  "quantity": %d,
                  "unitPrice": %s,
                  "deliveryDeadline": "%s",
                  "note": "%s"
                }
                """.formatted(
                farmer.getId(),
                product.getId(),
                quantity,
                unitPrice.toPlainString(),
                LocalDateTime.now().plusDays(2).withNano(0),
                note
        );

        String response = mvc.perform(post("/api/admin/procurements")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.quantity").value(quantity))
                .andReturn()
                .getResponse()
                .getContentAsString();

        JsonNode root = objectMapper.readTree(response);
        return root.path("data").path("id").asLong();
    }

    private Product onSaleProduct(String name, int stock) {
        Product product = Product.create(1L, farmer.getId(), name, "采购测试商品",
                new BigDecimal("9.99"), stock, "Shaanxi", "https://example.com/" + name + ".jpg");
        product.setOwnerType("FARMER");
        product.setSaleMode("NORMAL");
        product.setStatus(ProductStatus.ON_SALE.name());
        productMapper.insert(product);
        return product;
    }

    private User createUserWithRole(String username, String phone, String roleCode) {
        User user = User.create(username, passwordEncoder.encode(PASSWORD), phone);
        userMapper.insert(user);
        Role role = roleMapper.selectList(null).stream()
                .filter(candidate -> roleCode.equals(candidate.getCode()))
                .findFirst()
                .orElseThrow();
        userRoleMapper.insert(user.getId(), role.getId());
        return user;
    }

    private String login(String username) throws Exception {
        String response = mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(username, PASSWORD, null))))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        JsonNode root = objectMapper.readTree(response);
        return root.path("data").path("accessToken").asText();
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }
}
