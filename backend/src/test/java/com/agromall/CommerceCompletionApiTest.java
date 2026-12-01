package com.agromall;

import com.agromall.auth.application.AuthService;
import com.agromall.auth.api.LoginRequest;
import com.agromall.order.domain.Order;
import com.agromall.order.domain.OrderItem;
import com.agromall.order.infrastructure.OrderItemMapper;
import com.agromall.order.infrastructure.OrderMapper;
import com.agromall.payment.application.PaymentExpiryJob;
import com.agromall.payment.domain.PaymentRecord;
import com.agromall.payment.infrastructure.PaymentMapper;
import com.agromall.product.domain.Product;
import com.agromall.product.infrastructure.ProductMapper;
import com.agromall.user.domain.Role;
import com.agromall.user.domain.User;
import com.agromall.user.infrastructure.RoleMapper;
import com.agromall.user.infrastructure.UserMapper;
import com.agromall.user.infrastructure.UserRoleMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@ActiveProfiles("test")
class CommerceCompletionApiTest {
    private static final String PASSWORD = "Passw0rd!";
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired AuthService authService;
    @Autowired UserMapper userMapper;
    @Autowired RoleMapper roleMapper;
    @Autowired UserRoleMapper userRoleMapper;
    @Autowired BCryptPasswordEncoder encoder;
    @Autowired ProductMapper productMapper;
    @Autowired OrderMapper orderMapper;
    @Autowired OrderItemMapper orderItemMapper;
    @Autowired PaymentMapper paymentMapper;
    @Autowired PaymentExpiryJob paymentExpiryJob;

    @Test
    void paymentSalesLogisticsReviewAndReturnRefundFormOneFlow() throws Exception {
        User buyer = user("buyer", "USER");
        User farmer = user("farmer", "FARMER");
        User admin = user("admin", "ADMIN");
        String buyerToken = token(buyer), farmerToken = token(farmer), adminToken = token(admin);
        Product product = product(farmer, 20);
        Order order = order(buyer, farmer, product, 2);
        mvc.perform(get("/api/products/{id}", product.getId())).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.salesCount").value(0));
        pay(order.getId(), buyerToken);
        mvc.perform(get("/api/products/{id}", product.getId())).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.salesCount").value(2));
        mvc.perform(patch("/api/farmer/orders/{id}/ship", order.getId()).header("Authorization", bearer(farmerToken))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"carrier\":\"顺丰速运\",\"trackingNo\":\"SF10001\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.carrier").value("顺丰速运"));
        mvc.perform(get("/api/orders/{id}", order.getId()).header("Authorization", bearer(buyerToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.trackingNo").value("SF10001"));
        mvc.perform(patch("/api/orders/{id}/complete", order.getId()).header("Authorization", bearer(buyerToken)))
                .andExpect(status().isOk());
        OrderItem item = orderItemMapper.selectList(Wrappers.<OrderItem>lambdaQuery().eq(OrderItem::getOrderId, order.getId())).get(0);
        String review = "{\"orderItemId\":%d,\"rating\":5,\"content\":\"新鲜，包装也很好\"}".formatted(item.getId());
        mvc.perform(post("/api/orders/{id}/reviews", order.getId()).header("Authorization", bearer(buyerToken))
                        .contentType(MediaType.APPLICATION_JSON).content(review))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.rating").value(5));
        mvc.perform(post("/api/orders/{id}/reviews", order.getId()).header("Authorization", bearer(buyerToken))
                        .contentType(MediaType.APPLICATION_JSON).content(review))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/products/{id}/reviews", product.getId())).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));
        long afterSaleId = applyAfterSale(order.getId(), buyerToken, "RETURN_REFUND");
        mvc.perform(patch("/api/admin/after-sales/{id}/review", afterSaleId).header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"approve\":true,\"reviewNote\":\"同意退货\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("WAITING_RETURN"));
        mvc.perform(post("/api/after-sales/{id}/return", afterSaleId).header("Authorization", bearer(buyerToken))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"carrier\":\"圆通速递\",\"trackingNo\":\"YT10001\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("RETURNED"));
        mvc.perform(patch("/api/admin/after-sales/{id}/refund", afterSaleId).header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("REFUNDED"));
        assertThat(orderMapper.selectById(order.getId()).getStatus()).isEqualTo("REFUNDED");
        assertThat(productMapper.selectById(product.getId()).getStock()).isEqualTo(20);
        mvc.perform(get("/api/products/{id}", product.getId())).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.salesCount").value(0));
    }

    @Test
    void pendingRefundPreventsShipmentUntilReviewCompletes() throws Exception {
        User buyer = user("latebuyer", "USER"), farmer = user("latefarmer", "FARMER"), admin = user("lateadmin", "ADMIN");
        Product product = product(farmer, 10);
        Order order = order(buyer, farmer, product, 3);
        String buyerToken = token(buyer), farmerToken = token(farmer), adminToken = token(admin);
        pay(order.getId(), buyerToken);
        long afterSaleId = applyAfterSale(order.getId(), buyerToken, "REFUND");
        mvc.perform(patch("/api/farmer/orders/{id}/ship", order.getId()).header("Authorization", bearer(farmerToken))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"carrier\":\"顺丰速运\",\"trackingNo\":\"SF20001\"}"))
                .andExpect(status().isConflict());
        mvc.perform(patch("/api/admin/after-sales/{id}/review", afterSaleId).header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"approve\":true}"))
                .andExpect(status().isOk());
        assertThat(orderMapper.selectById(order.getId()).getStatus()).isEqualTo("REFUNDED");
        assertThat(productMapper.selectById(product.getId()).getStock()).isEqualTo(10);
        assertThat(paymentMapper.selectPendingByOrder(order.getId())).isNull();
    }

    @Test
    void pendingShipmentRefundRestoresStockAndRemovesSales() throws Exception {
        User buyer = user("refundbuyer", "USER"), farmer = user("refundfarmer", "FARMER"), admin = user("refundadmin", "ADMIN");
        Product product = product(farmer, 10);
        Order order = order(buyer, farmer, product, 3);
        String buyerToken = token(buyer), adminToken = token(admin);
        pay(order.getId(), buyerToken);
        long afterSaleId = applyAfterSale(order.getId(), buyerToken, "REFUND");
        mvc.perform(patch("/api/admin/after-sales/{id}/review", afterSaleId).header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"approve\":true}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("REFUNDED"));
        assertThat(productMapper.selectById(product.getId()).getStock()).isEqualTo(10);
        assertThat(productMapper.selectSoldCount(product.getId())).isZero();
    }

    @Test
    void expiredPaymentCancelsOrderAndRestoresStockOnlyOnce() throws Exception {
        User buyer = user("expirybuyer", "USER"), farmer = user("expiryfarmer", "FARMER");
        Product product = product(farmer, 10);
        Order order = order(buyer, farmer, product, 3);
        String buyerToken = token(buyer);
        mvc.perform(post("/api/orders/{id}/payment", order.getId()).header("Authorization", bearer(buyerToken)))
                .andExpect(status().isOk());
        PaymentRecord payment = paymentMapper.selectPendingByOrder(order.getId());
        payment.setExpiresAt(LocalDateTime.now().minusMinutes(1));
        paymentMapper.updateById(payment);

        paymentExpiryJob.closeExpiredPayments();

        assertThat(orderMapper.selectById(order.getId()).getStatus()).isEqualTo("CANCELLED");
        assertThat(paymentMapper.selectByPaymentNo(payment.getPaymentNo()).getStatus()).isEqualTo("CLOSED");
        assertThat(productMapper.selectById(product.getId()).getStock()).isEqualTo(10);
        paymentExpiryJob.closeExpiredPayments();
        assertThat(productMapper.selectById(product.getId()).getStock()).isEqualTo(10);
    }

    @Test
    void passwordChangesInvalidateOldTokensAndResetTokensAreSingleUse() throws Exception {
        User user = user("security", "USER");
        String oldToken = token(user);
        mvc.perform(put("/api/user/password").header("Authorization", bearer(oldToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"Passw0rd!\",\"newPassword\":\"Newpass1\"}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/auth/me").header("Authorization", bearer(oldToken))).andExpect(status().isUnauthorized());
        String tokenBeforeReset = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"%s\",\"password\":\"Newpass1\"}".formatted(user.getUsername())))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String jwt = objectMapper.readTree(tokenBeforeReset).path("data").path("accessToken").asText();
        String response = mvc.perform(post("/api/auth/password/forgot").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifier\":\"%s\"}".formatted(user.getUsername())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.resetToken").isString())
                .andReturn().getResponse().getContentAsString();
        String resetToken = objectMapper.readTree(response).path("data").path("resetToken").asText();
        mvc.perform(post("/api/auth/password/reset").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"%s\",\"newPassword\":\"12345678\"}".formatted(resetToken)))
                .andExpect(status().isBadRequest());
        String body = "{\"token\":\"%s\",\"newPassword\":\"Resetpass1\"}".formatted(resetToken);
        mvc.perform(post("/api/auth/password/reset").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
        mvc.perform(post("/api/auth/password/reset").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/auth/me").header("Authorization", bearer(jwt))).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"%s\",\"password\":\"Resetpass1\"}".formatted(user.getUsername())))
                .andExpect(status().isOk());
    }

    @Test
    void statisticsUsePaidOrdersAndSuperAdminControlsSystemAccess() throws Exception {
        User buyer = user("statsbuyer", "USER"), farmer = user("statsfarmer", "FARMER");
        User admin = user("statsadmin", "ADMIN"), superAdmin = user("statssuper", "ADMIN", "SUPER_ADMIN");
        Product product = product(farmer, 10);
        Order order = order(buyer, farmer, product, 4);
        pay(order.getId(), token(buyer));
        mvc.perform(get("/api/admin/statistics").header("Authorization", bearer(token(admin))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.salesAmount").value(50.0))
                .andExpect(jsonPath("$.data.salesQuantity").value(4))
                .andExpect(jsonPath("$.data.dailySales.length()").value(14))
                .andExpect(jsonPath("$.data.dailySales[0].day").value(java.time.LocalDate.now().toString()))
                .andExpect(jsonPath("$.data.dailySales[0].salesQuantity").value(4))
                .andExpect(jsonPath("$.data.farmerRanking[0].farmerName").value(farmer.getUsername()));
        mvc.perform(get("/api/admin/system/admins").header("Authorization", bearer(token(admin))))
                .andExpect(status().isForbidden());
        User superOnly = user("statssuperonly", "SUPER_ADMIN");
        String superOnlyToken = authService.login(new LoginRequest(superOnly.getUsername(), PASSWORD, "ADMIN", false)).accessToken();
        mvc.perform(get("/api/admin/statistics").header("Authorization", bearer(superOnlyToken)))
                .andExpect(status().isOk());
        mvc.perform(get("/api/admin/system/admins").header("Authorization", bearer(superOnlyToken)))
                .andExpect(status().isOk());
        String superToken = token(superAdmin);
        String username = "createdadmin" + System.nanoTime();
        mvc.perform(post("/api/admin/system/admins").header("Authorization", bearer(superToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"%s\",\"password\":\"Passw0rd!\",\"phone\":\"139%08d\"}"
                                .formatted(username, Math.floorMod((int) System.nanoTime(), 100000000))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.roles[0]").value("ADMIN"));
        mvc.perform(get("/api/admin/system/audit-logs").header("Authorization", bearer(superToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data[0].resourcePath").value("/api/admin/system/admins"));
    }

    private User user(String prefix, String... roles) {
        long value = System.nanoTime();
        User user = User.create(prefix + value, encoder.encode(PASSWORD), "139" + "%08d".formatted(Math.floorMod((int) value, 100000000)));
        userMapper.insert(user);
        for (String code : roles) {
            Role role = roleMapper.selectOne(Wrappers.<Role>lambdaQuery().eq(Role::getCode, code));
            userRoleMapper.insert(user.getId(), role.getId());
        }
        return user;
    }

    private Product product(User farmer, int stock) {
        Product product = Product.create(1L, farmer.getId(), "验收苹果", "真实订单测试",
                new BigDecimal("12.50"), stock, "陕西", "https://example.com/apple.jpg");
        product.approve(farmer.getId(), LocalDateTime.now());
        productMapper.insert(product);
        return product;
    }

    private Order order(User buyer, User farmer, Product product, int quantity) {
        Order order = Order.create("COMPLETE" + System.nanoTime(), buyer.getId(), farmer.getId(),
                product.getPrice().multiply(BigDecimal.valueOf(quantity)), "验收买家", "13800000000", "广州验收地址");
        orderMapper.insert(order);
        orderItemMapper.insert(OrderItem.create(order.getId(), product.getId(), product.getName(), product.getImageUrl(),
                product.getOriginPlace(), product.getPrice(), quantity));
        productMapper.deductStock(product.getId(), quantity);
        return order;
    }

    private void pay(Long orderId, String token) throws Exception {
        String response = mvc.perform(post("/api/orders/{id}/payment", orderId).header("Authorization", bearer(token)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String paymentNo = objectMapper.readTree(response).path("data").path("paymentNo").asText();
        mvc.perform(post("/api/payments/sandbox/simulate").header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paymentNo\":\"%s\",\"result\":\"SUCCESS\"}".formatted(paymentNo)))
                .andExpect(status().isOk());
    }

    private long applyAfterSale(Long orderId, String token, String type) throws Exception {
        String response = mvc.perform(post("/api/after-sales").header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":%d,\"type\":\"%s\",\"reason\":\"验收售后\",\"evidenceUrl\":\"/evidence.jpg\"}"
                                .formatted(orderId, type)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).path("data").path("id").asLong();
    }

    private String token(User user) {
        return authService.login(new LoginRequest(user.getUsername(), PASSWORD, null, false)).accessToken();
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }
}
