package com.salesmanager.test.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.Date;
import java.util.Optional;
import java.util.UUID;

import javax.inject.Inject;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.salesmanager.core.business.exception.ServiceException;
import com.salesmanager.core.business.repositories.order.OrderRepository;
import com.salesmanager.core.business.services.customer.CustomerService;
import com.salesmanager.core.business.services.merchant.MerchantStoreService;
import com.salesmanager.core.business.services.order.OrderService;
import com.salesmanager.core.business.services.reference.country.CountryService;
import com.salesmanager.core.business.services.reference.currency.CurrencyService;
import com.salesmanager.core.business.services.reference.init.InitializationDatabase;
import com.salesmanager.core.business.services.reference.language.LanguageService;
import com.salesmanager.core.business.services.reference.zone.ZoneService;
import com.salesmanager.core.model.common.Billing;
import com.salesmanager.core.model.common.Delivery;
import com.salesmanager.core.model.customer.Customer;
import com.salesmanager.core.model.customer.CustomerGender;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.order.Order;
import com.salesmanager.core.model.order.orderproduct.OrderProduct;
import com.salesmanager.core.model.order.orderproduct.OrderProductPrice;
import com.salesmanager.core.model.order.orderstatus.OrderStatus;
import com.salesmanager.core.model.payments.PaymentType;
import com.salesmanager.core.model.reference.country.Country;
import com.salesmanager.core.model.reference.currency.Currency;
import com.salesmanager.core.model.reference.language.Language;
import com.salesmanager.core.model.reference.zone.Zone;
import com.salesmanager.test.configuration.ConfigurationTest;

/**
 * Integration Test 3 - Order (Service -> Repository -> H2 Database).
 * Kiểm thử tạo Order gắn với Customer, lưu & đọc từ DB, và kiểm chứng cơ chế Transaction Rollback.
 */
@ExtendWith(SpringExtension.class)
@SpringBootTest(classes = ConfigurationTest.class)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@Tag("integration")
public class OrderIntegrationTest {

    @Inject
    private InitializationDatabase initializationDatabase;

    @Inject
    private MerchantStoreService merchantService;

    @Inject
    private LanguageService languageService;

    @Inject
    private CurrencyService currencyService;

    @Inject
    private CountryService countryService;

    @Inject
    private ZoneService zoneService;

    @Inject
    private CustomerService customerService;

    @Inject
    private OrderService orderService;

    @Inject
    private OrderRepository orderRepository;

    @Inject
    private PlatformTransactionManager transactionManager;

    @PersistenceContext
    private EntityManager entityManager;

    private MerchantStore defaultStore;
    private Language en;
    private Currency usd;
    private Country us;
    private Zone vt;

    @BeforeAll
    void initReferenceData() throws ServiceException {
        if (initializationDatabase.isEmpty()) {
            initializationDatabase.populate("TEST");
        }
    }

    @BeforeEach
    void setUp() throws ServiceException {
        defaultStore = merchantService.getByCode(MerchantStore.DEFAULT_STORE);
        en = languageService.getByCode("en");
        usd = currencyService.getByCode("USD");
        us = countryService.getByCode("US");
        vt = zoneService.getByCode("VT");
    }

    private Billing buildBilling() {
        Billing billing = new Billing();
        billing.setFirstName("Integration");
        billing.setLastName("Buyer");
        billing.setAddress("100 Test Ave");
        billing.setCity("Burlington");
        billing.setPostalCode("05401");
        billing.setCountry(us);
        billing.setZone(vt);
        return billing;
    }

    private Delivery buildDelivery() {
        Delivery delivery = new Delivery();
        delivery.setFirstName("Integration");
        delivery.setLastName("Buyer");
        delivery.setAddress("100 Test Ave");
        delivery.setCity("Burlington");
        delivery.setPostalCode("05401");
        delivery.setCountry(us);
        delivery.setZone(vt);
        return delivery;
    }

    private Order buildOrder(Customer customer, String sku, BigDecimal total) {
        Order order = new Order();
        order.setDatePurchased(new Date());
        order.setLastModified(new Date());
        order.setCurrency(usd);
        order.setCurrencyValue(BigDecimal.ONE);
        order.setMerchant(defaultStore);
        order.setCustomerId(customer.getId());
        order.setCustomerEmailAddress(customer.getEmailAddress());
        order.setBilling(buildBilling());
        order.setDelivery(buildDelivery());
        order.setPaymentType(PaymentType.MONEYORDER);
        order.setPaymentModuleCode("moneyorder");
        order.setStatus(OrderStatus.ORDERED);
        order.setCustomerAgreement(true);
        order.setConfirmedAddress(true);
        order.setTotal(total);

        OrderProduct item = new OrderProduct();
        item.setSku(sku);
        item.setProductName("Integration Item " + sku);
        item.setProductQuantity(2);
        item.setOneTimeCharge(total);
        item.setOrder(order);

        OrderProductPrice price = new OrderProductPrice();
        price.setDefaultPrice(true);
        price.setProductPrice(total);
        price.setProductPriceCode("baseprice");
        price.setOrderProduct(item);
        item.getPrices().add(price);

        order.getOrderProducts().add(item);
        return order;
    }

    @Test
    @Transactional
    @DisplayName("IT-ORD-01: Tạo Order gắn Customer, lưu DB và xác minh đầy đủ thông tin đơn hàng")
    void createOrder_withCustomer_persistsAndLoadsFromDatabase() throws ServiceException {
        String suffix = UUID.randomUUID().toString().substring(0, 8);

        Customer customer = new Customer();
        customer.setMerchantStore(defaultStore);
        customer.setDefaultLanguage(en);
        customer.setEmailAddress("it.order." + suffix + "@example.com");
        customer.setNick("it_buyer_" + suffix);
        customer.setPassword("secret123");
        customer.setGender(CustomerGender.M);
        customer.setBilling(buildBilling());
        customer.setDelivery(buildDelivery());
        customerService.create(customer);
        assertThat(customer.getId()).isNotNull().isPositive();

        Order order = buildOrder(customer, "IT-ORD-SKU-" + suffix, new BigDecimal("120.50"));
        orderService.create(order);
        entityManager.flush();
        Long orderId = order.getId();
        assertThat(orderId).isNotNull().isPositive();

        entityManager.clear();
        Optional<Order> fetchedOpt = orderRepository.findById(orderId);
        assertThat(fetchedOpt).isPresent();
        Order fetched = fetchedOpt.get();
        assertThat(fetched.getCustomerId()).isEqualTo(customer.getId());
        assertThat(fetched.getCustomerEmailAddress()).isEqualTo(customer.getEmailAddress());
        assertThat(fetched.getStatus()).isEqualTo(OrderStatus.ORDERED);
        assertThat(fetched.getTotal()).isEqualByComparingTo(new BigDecimal("120.50"));
        assertThat(fetched.getOrderProducts())
            .hasSize(1)
            .anySatisfy(p -> {
                assertThat(p.getSku()).isEqualTo("IT-ORD-SKU-" + suffix);
                assertThat(p.getProductQuantity()).isEqualTo(2);
            });
    }

    @Test
    @DisplayName("IT-ORD-02: Kiểm chứng Transaction Rollback - khi xảy ra lỗi trong transaction thì Order không bị lưu vào DB")
    void transactionRollback_whenExceptionOccurs_doesNotPersistOrder() {
        TransactionTemplate txTemplate = new TransactionTemplate(transactionManager);
        txTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        final Long[] rolledBackOrderId = new Long[1];
        String suffix = UUID.randomUUID().toString().substring(0, 8);

        assertThatThrownBy(() -> txTemplate.execute(status -> {
            try {
                Customer customer = new Customer();
                customer.setMerchantStore(defaultStore);
                customer.setDefaultLanguage(en);
                customer.setEmailAddress("it.rollback." + suffix + "@example.com");
                customer.setNick("it_rb_" + suffix);
                customer.setPassword("secret123");
                customer.setGender(CustomerGender.F);
                customer.setBilling(buildBilling());
                customer.setDelivery(buildDelivery());
                customerService.create(customer);

                Order order = buildOrder(customer, "IT-RB-SKU-" + suffix, new BigDecimal("55.00"));
                orderService.create(order);
                rolledBackOrderId[0] = order.getId();
                assertThat(rolledBackOrderId[0]).isNotNull().isPositive();
            } catch (ServiceException e) {
                throw new RuntimeException(e);
            }
            // Giả lập lỗi giữa chừng để kích hoạt rollback transaction
            throw new IllegalStateException("Simulated failure to verify transaction rollback");
        })).isInstanceOf(IllegalStateException.class)
           .hasMessageContaining("Simulated failure");

        assertThat(rolledBackOrderId[0]).isNotNull();
        // Sau khi transaction rollback, bản ghi Order không được tồn tại trong DB
        assertThat(orderRepository.findById(rolledBackOrderId[0])).isEmpty();
    }
}
