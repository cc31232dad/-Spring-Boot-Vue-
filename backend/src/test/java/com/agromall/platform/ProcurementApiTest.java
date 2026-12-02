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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import com.agromall.platform.application.ProcurementService;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Comparator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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
    @Autowired private PlatformTransactionManager transactionManager;
    @Autowired private ProcurementService procurementService;

    private User admin;
    private User farmer;
    private String adminToken;
    private String farmerToken;

    @BeforeEach
    void setUp() throws Exception {
        PlatformFundAccount account=fundAccountMapper.selectById(1L);
        account.setBalance(BigDecimal.ZERO);
        account.setFrozenAmount(BigDecimal.ZERO);
        fundAccountMapper.updateById(account);
        admin = createUserWithRole("procurement-admin", "13900000401", "ADMIN");
        farmer = createUserWithRole("procurement-farmer", "13900000402", "FARMER");
        adminToken = login("procurement-admin");
        farmerToken = login("procurement-farmer");
    }

    @Test
    void fundsFailureRollsBackFarmerStockAtTransactionBoundary() throws Exception {
        Product product=onSaleProduct("事务回滚",10);
        long id=createProcurement(product,4,new BigDecimal("200.00"),"资金失败");
        TransactionTemplate transaction=new TransactionTemplate(transactionManager);
        transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_NESTED);
        assertThatThrownBy(()->transaction.execute(status->procurementService.accept(farmer.getId(),id)))
                .isInstanceOf(com.agromall.common.exception.BusinessException.class);
        assertThat(productMapper.selectById(product.getId()).getStock()).isEqualTo(10);
        assertThat(procurementMapper.selectById(id).getStatus()).isEqualTo("PENDING_FARMER");
        assertThat(fundAccountMapper.selectById(1L).getFrozenAmount()).isEqualByComparingTo("0");
    }

    @Test
    void acceptedCancellationRestoresReservationsOnceAndPendingCancellationDoesNotChangeThem() throws Exception {
        Product product = onSaleProduct("取消采购", 20);
        fundAccountMapper.topUp(1L,new BigDecimal("100.00"));
        long pending=createProcurement(product,2,new BigDecimal("5.00"),"待接受取消");
        mvc.perform(patch("/api/admin/procurements/{id}/cancel",pending).header("Authorization",bearer(adminToken))).andExpect(status().isOk());
        assertThat(productMapper.selectById(product.getId()).getStock()).isEqualTo(20);
        assertThat(fundAccountMapper.selectById(1L).getFrozenAmount()).isEqualByComparingTo("0");
        long accepted=createProcurement(product,4,new BigDecimal("5.00"),"接受取消");
        farmerAction(accepted,"accept");
        mvc.perform(patch("/api/admin/procurements/{id}/cancel",accepted).header("Authorization",bearer(adminToken))).andExpect(status().isOk());
        mvc.perform(patch("/api/admin/procurements/{id}/cancel",accepted).header("Authorization",bearer(adminToken))).andExpect(status().isConflict());
        assertThat(productMapper.selectById(product.getId()).getStock()).isEqualTo(20);
        assertThat(fundAccountMapper.selectById(1L).getFrozenAmount()).isEqualByComparingTo("0");
    }

    @Test
    void metadataValidationAndAdminPermissionsAreEnforced() throws Exception {
        mvc.perform(post("/api/admin/platform/funds/top-ups").header("Authorization",bearer(adminToken))
                .contentType(MediaType.APPLICATION_JSON).content("{\"amount\":null,\"source\":\"测试\",\"reason\":\"采购\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/admin/platform/funds/ledger").header("Authorization",bearer(farmerToken)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/procurements").header("Authorization",bearer(farmerToken)))
                .andExpect(status().isForbidden());
        Product product=onSaleProduct("参数校验",20);
        mvc.perform(post("/api/admin/procurements").header("Authorization",bearer(adminToken))
                .contentType(MediaType.APPLICATION_JSON).content(procurementBody(product,0,"5.00")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void createRejectsUnreviewedOrWrongOwnerProduct() throws Exception {
        Product product = onSaleProduct("非法来源", 20);
        product.setStatus("PENDING_REVIEW");
        productMapper.updateById(product);
        mvc.perform(post("/api/admin/procurements").header("Authorization", bearer(adminToken))
                .contentType(MediaType.APPLICATION_JSON).content(procurementBody(product, 3, "2.00")))
                .andExpect(status().isConflict());
        product.setStatus("ON_SALE");
        product.setFarmerId(admin.getId());
        productMapper.updateById(product);
        mvc.perform(post("/api/admin/procurements").header("Authorization", bearer(adminToken))
                .contentType(MediaType.APPLICATION_JSON).content(procurementBody(product, 3, "2.00")))
                .andExpect(status().isForbidden());
    }

    @Test
    void farmerListsOnlyOwnProcurementsWithProductAndFarmerNames() throws Exception {
        Product product = onSaleProduct("本人采购", 20);
        long id = createProcurement(product, 3, new BigDecimal("2.00"), "说明");
        mvc.perform(get("/api/farmer/procurements").header("Authorization", bearer(farmerToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].id").value(id))
                .andExpect(jsonPath("$.data[0].productName").value("本人采购"))
                .andExpect(jsonPath("$.data[0].farmerName").value("procurement-farmer"));
        User other = createUserWithRole("procurement-other", "13900000403", "FARMER");
        String token = login(other.getUsername());
        mvc.perform(get("/api/farmer/procurements").header("Authorization", bearer(token)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(0));
        mvc.perform(patch("/api/farmer/procurements/{id}/accept", id)
                        .header("Authorization", bearer(token)))
                .andExpect(status().isForbidden());
    }

    @Test
    void refusalAndConfirmedReturnRestoreStockAndFrozenFundsOnce() throws Exception {
        Product product = onSaleProduct("退回苹果", 20);
        fundAccountMapper.topUp(1L, new BigDecimal("100.00"));
        long id = createProcurement(product, 4, new BigDecimal("5.00"), "退回测试");
        farmerAction(id, "accept");
        farmerAction(id, "ship");
        mvc.perform(patch("/api/admin/procurements/{id}/reject-receipt", id)
                        .header("Authorization", bearer(adminToken)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"质量不符\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("RETURNING"))
                .andExpect(jsonPath("$.data.returnReason").value("质量不符"));
        assertThat(productMapper.selectById(product.getId()).getStock()).isEqualTo(16);
        farmerAction(id, "confirm-return");
        assertThat(productMapper.selectById(product.getId()).getStock()).isEqualTo(20);
        assertThat(fundAccountMapper.selectById(1L).getFrozenAmount()).isEqualByComparingTo("0");
        mvc.perform(patch("/api/farmer/procurements/{id}/confirm-return", id)
                        .header("Authorization", bearer(farmerToken))).andExpect(status().isConflict());
        mvc.perform(get("/api/admin/platform/funds/ledger").header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data[?(@.referenceId == " + id + ")]").value(org.hamcrest.Matchers.hasSize(2)));
        mvc.perform(get("/api/admin/procurements/{id}/trace", id).header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.events[*].action").value(org.hamcrest.Matchers.contains(
                        "CREATED", "ACCEPTED", "SHIPPED", "RECEIPT_REJECTED", "RETURN_CONFIRMED")))
                .andExpect(jsonPath("$.data.events[3].note").value("质量不符"))
                .andExpect(jsonPath("$.data.funds[*].type").value(org.hamcrest.Matchers.contains("FREEZE", "RELEASE")));
        mvc.perform(get("/api/farmer/procurements/{id}/history", id).header("Authorization", bearer(farmerToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data[4].operatorId").value(farmer.getId()))
                .andExpect(jsonPath("$.data[4].createdAt").isNotEmpty());
        mvc.perform(get("/api/admin/procurements/{id}/trace", id).header("Authorization", bearer(farmerToken)))
                .andExpect(status().isForbidden());
    }

    @Test
    void receivingSameSourceReusesPlatformProductAndSettlesOnlyOnce() throws Exception {
        Product product = onSaleProduct("复用苹果", 30);
        fundAccountMapper.topUp(1L, new BigDecimal("100.00"));
        long first = createProcurement(product, 4, new BigDecimal("5.00"), "第一次");
        farmerAction(first, "accept"); farmerAction(first, "ship");
        receive(first);
        long second = createProcurement(product, 2, new BigDecimal("5.00"), "第二次");
        farmerAction(second, "accept"); farmerAction(second, "ship");
        receive(second);
        assertThat(procurementMapper.selectById(first).getPlatformProductId())
                .isEqualTo(procurementMapper.selectById(second).getPlatformProductId());
        assertThat(productMapper.selectById(product.getId()).getStock()).isEqualTo(24);
        Product platform = productMapper.selectById(procurementMapper.selectById(first).getPlatformProductId());
        assertThat(platform.getOwnerType()).isEqualTo("PLATFORM");
        assertThat(platform.getSaleMode()).isEqualTo("SECKILL_ONLY");
        assertThat(platform.getStock()).isZero();
        assertThat(fundAccountMapper.selectById(1L).getBalance()).isEqualByComparingTo("70");
        mvc.perform(patch("/api/admin/procurements/{id}/receive", first)
                .header("Authorization", bearer(adminToken))).andExpect(status().isConflict());
        mvc.perform(get("/api/admin/platform/inventory").header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data[?(@.platformProductId == " + platform.getId() + ")].availableStock").value(org.hamcrest.Matchers.contains(6)));
        mvc.perform(get("/api/admin/platform/inventory/{id}/ledger",platform.getId()).header("Authorization",bearer(adminToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].type").value("PROCUREMENT_RECEIVE"))
                .andExpect(jsonPath("$.data[0].availableAfter").value(6));
        mvc.perform(get("/api/admin/procurements/{id}/trace", first).header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.events[3].action").value("RECEIVED"))
                .andExpect(jsonPath("$.data.inventory[0].quantity").value(4))
                .andExpect(jsonPath("$.data.funds[1].type").value("SETTLE"));
        mvc.perform(get("/api/admin/platform/funds/ledger").header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data[?(@.referenceId == " + first + ")]").value(org.hamcrest.Matchers.hasSize(2)))
                .andExpect(jsonPath("$.data[?(@.referenceId == " + second + ")]").value(org.hamcrest.Matchers.hasSize(2)));
    }

    @Test
    void adminCanCreateListAndCancelProcurements() throws Exception {
        Product product = onSaleProduct("采购苹果", 40);

        long procurementId = createProcurement(product, 12, new BigDecimal("3.20"), "待采购苹果");

        mvc.perform(get("/api/admin/procurements")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.id == " + procurementId + ")].status").value(org.hamcrest.Matchers.contains(ProcurementStatus.PENDING_FARMER.name())));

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

    private String procurementBody(Product product, int quantity, String price) {
        return """
                {"farmerId":%d,"sourceProductId":%d,"quantity":%d,"unitPrice":%s,"deliveryDeadline":"%s"}
                """.formatted(farmer.getId(), product.getId(), quantity, price, LocalDateTime.now().plusDays(2));
    }

    private void farmerAction(long id, String action) throws Exception {
        mvc.perform(patch("/api/farmer/procurements/{id}/{action}", id, action)
                .header("Authorization", bearer(farmerToken))).andExpect(status().isOk());
    }

    private void receive(long id) throws Exception {
        mvc.perform(patch("/api/admin/procurements/{id}/receive", id)
                .header("Authorization", bearer(adminToken))).andExpect(status().isOk());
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
