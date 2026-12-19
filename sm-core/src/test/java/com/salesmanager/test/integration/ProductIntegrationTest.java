package com.salesmanager.test.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Date;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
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
import org.springframework.transaction.annotation.Transactional;

import com.salesmanager.core.business.exception.ServiceException;
import com.salesmanager.core.business.repositories.catalog.product.ProductRepository;
import com.salesmanager.core.business.services.catalog.category.CategoryService;
import com.salesmanager.core.business.services.catalog.product.ProductService;
import com.salesmanager.core.business.services.catalog.product.type.ProductTypeService;
import com.salesmanager.core.business.services.merchant.MerchantStoreService;
import com.salesmanager.core.business.services.reference.init.InitializationDatabase;
import com.salesmanager.core.business.services.reference.language.LanguageService;
import com.salesmanager.core.model.catalog.category.Category;
import com.salesmanager.core.model.catalog.category.CategoryDescription;
import com.salesmanager.core.model.catalog.product.Product;
import com.salesmanager.core.model.catalog.product.availability.ProductAvailability;
import com.salesmanager.core.model.catalog.product.description.ProductDescription;
import com.salesmanager.core.model.catalog.product.price.ProductPrice;
import com.salesmanager.core.model.catalog.product.price.ProductPriceDescription;
import com.salesmanager.core.model.catalog.product.type.ProductType;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.reference.language.Language;
import com.salesmanager.test.configuration.ConfigurationTest;

/**
 * Integration Test 2 - Product (Service -> Repository -> H2 Database).
 * Kiểm thử tạo Product, lưu DB, truy vấn qua Repository, quan hệ Product - Category và cập nhật.
 */
@ExtendWith(SpringExtension.class)
@SpringBootTest(classes = ConfigurationTest.class)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@Tag("integration")
public class ProductIntegrationTest {

    @Inject
    private InitializationDatabase initializationDatabase;

    @Inject
    private MerchantStoreService merchantService;

    @Inject
    private LanguageService languageService;

    @Inject
    private ProductTypeService productTypeService;

    @Inject
    private CategoryService categoryService;

    @Inject
    private ProductService productService;

    @Inject
    private ProductRepository productRepository;

    @PersistenceContext
    private EntityManager entityManager;

    private MerchantStore defaultStore;
    private Language en;
    private ProductType generalType;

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
        generalType = productTypeService.getProductType(ProductType.GENERAL_TYPE);
    }

    @Test
    @Transactional
    @DisplayName("IT-PRD-01: Lưu Product liên kết Category vào DB, truy vấn Repository và cập nhật thông tin")
    void productPersistenceAndCategoryRelation_worksEndToEndWithDatabase() throws ServiceException {
        String suffix = UUID.randomUUID().toString().substring(0, 8);

        // 1. Tạo Category trước
        Category category = new Category();
        category.setMerchantStore(defaultStore);
        category.setCode("IT-PRDCAT-" + suffix);
        CategoryDescription catDesc = new CategoryDescription();
        catDesc.setName("Electronics " + suffix);
        catDesc.setLanguage(en);
        catDesc.setCategory(category);
        category.getDescriptions().add(catDesc);
        categoryService.create(category);

        // 2. Tạo Product gắn với Category, Availability và Price
        String sku = "IT-SKU-" + suffix;
        Product product = new Product();
        product.setSku(sku);
        product.setAvailable(true);
        product.setDateAvailable(new Date());
        product.setMerchantStore(defaultStore);
        product.setType(generalType);
        product.getCategories().add(category);

        ProductDescription desc = new ProductDescription();
        desc.setName("Integration Laptop " + suffix);
        desc.setDescription("Initial laptop description");
        desc.setLanguage(en);
        desc.setProduct(product);
        product.getDescriptions().add(desc);

        ProductAvailability availability = new ProductAvailability();
        availability.setProductDateAvailable(new Date());
        availability.setProductQuantity(20);
        availability.setRegion("*");
        availability.setProduct(product);

        ProductPrice price = new ProductPrice();
        price.setDefaultPrice(true);
        price.setProductPriceAmount(new BigDecimal("499.99"));
        price.setProductAvailability(availability);
        ProductPriceDescription priceDesc = new ProductPriceDescription();
        priceDesc.setName("Base price");
        priceDesc.setLanguage(en);
        priceDesc.setProductPrice(price);
        Set<ProductPriceDescription> priceDescs = new HashSet<>();
        priceDescs.add(priceDesc);
        price.setDescriptions(priceDescs);

        availability.getPrices().add(price);
        product.getAvailabilities().add(availability);

        Product saved = productService.saveProduct(product);
        entityManager.flush();
        Long productId = saved.getId();
        assertThat(productId).isNotNull().isPositive();

        // 3. Truy vấn lại từ ProductRepository và xác minh quan hệ Product - Category
        entityManager.clear();
        Optional<Product> loadedOpt = productRepository.findById(productId);
        assertThat(loadedOpt).isPresent();
        Product loaded = loadedOpt.get();
        assertThat(loaded.getSku()).isEqualTo(sku);
        assertThat(loaded.isAvailable()).isTrue();
        assertThat(loaded.getCategories())
            .hasSize(1)
            .anySatisfy(c -> assertThat(c.getCode()).isEqualTo(category.getCode()));
        assertThat(loaded.getDescriptions())
            .anySatisfy(d -> assertThat(d.getName()).isEqualTo("Integration Laptop " + suffix));

        // 4. Cập nhật thông tin sản phẩm và kiểm tra lại trong DB
        loaded.setAvailable(false);
        loaded.getDescriptions().iterator().next().setName("Updated Laptop " + suffix);
        productService.update(loaded);
        entityManager.flush();
        entityManager.clear();

        Optional<Product> reloaded = productRepository.findById(productId);
        assertThat(reloaded).isPresent();
        assertThat(reloaded.get().isAvailable()).isFalse();
        assertThat(reloaded.get().getDescriptions().iterator().next().getName())
            .isEqualTo("Updated Laptop " + suffix);
    }
}
