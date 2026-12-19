package com.salesmanager.test.integration;

import static org.assertj.core.api.Assertions.assertThat;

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
import com.salesmanager.core.business.repositories.catalog.category.CategoryRepository;
import com.salesmanager.core.business.services.catalog.category.CategoryService;
import com.salesmanager.core.business.services.merchant.MerchantStoreService;
import com.salesmanager.core.business.services.reference.init.InitializationDatabase;
import com.salesmanager.core.business.services.reference.language.LanguageService;
import com.salesmanager.core.model.catalog.category.Category;
import com.salesmanager.core.model.catalog.category.CategoryDescription;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.reference.language.Language;
import com.salesmanager.test.configuration.ConfigurationTest;

/**
 * Integration Test 1 - Category (Service -> Repository -> H2 Database).
 * Kiểm thử kết nối thật: Tạo, lưu, đọc lại, cập nhật và xóa Category.
 */
@ExtendWith(SpringExtension.class)
@SpringBootTest(classes = ConfigurationTest.class)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@Tag("integration")
public class CategoryIntegrationTest {

    @Inject
    private InitializationDatabase initializationDatabase;

    @Inject
    private MerchantStoreService merchantService;

    @Inject
    private LanguageService languageService;

    @Inject
    private CategoryService categoryService;

    @Inject
    private CategoryRepository categoryRepository;

    @PersistenceContext
    private EntityManager entityManager;

    private MerchantStore defaultStore;
    private Language en;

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
    }

    private Category buildCategory(String code, String name) {
        Category category = new Category();
        category.setMerchantStore(defaultStore);
        category.setCode(code);
        category.setVisible(true);
        category.setSortOrder(1);

        CategoryDescription desc = new CategoryDescription();
        desc.setName(name);
        desc.setTitle(name);
        desc.setSeUrl(code.toLowerCase());
        desc.setLanguage(en);
        desc.setCategory(category);

        Set<CategoryDescription> descriptions = new HashSet<>();
        descriptions.add(desc);
        category.setDescriptions(descriptions);
        return category;
    }

    @Test
    @Transactional
    @DisplayName("IT-CAT-01: Tạo, đọc lại, cập nhật và xóa Category trực tiếp qua Service & Repository")
    void categoryCrudLifecycle_persistsAndUpdatesInDatabase() throws ServiceException {
        String code = "IT-CAT-" + UUID.randomUUID().toString().substring(0, 8);
        Category category = buildCategory(code, "Integration Category Initial");

        // 1. Create via Service
        categoryService.create(category);
        entityManager.flush();
        Long createdId = category.getId();
        assertThat(createdId).isNotNull().isPositive();

        // 2. Read back directly from JPA Repository
        entityManager.clear();
        Optional<Category> fromRepo = categoryRepository.findById(createdId);
        assertThat(fromRepo).isPresent();
        assertThat(fromRepo.get().getCode()).isEqualTo(code);
        assertThat(fromRepo.get().getDescriptions())
            .hasSize(1)
            .anySatisfy(d -> assertThat(d.getName()).isEqualTo("Integration Category Initial"));

        // 3. Update via Service and verify persistence
        Category toUpdate = categoryService.getById(createdId, defaultStore.getId());
        assertThat(toUpdate).isNotNull();
        toUpdate.setSortOrder(99);
        toUpdate.setVisible(false);
        toUpdate.getDescriptions().iterator().next().setName("Integration Category Updated");
        categoryService.update(toUpdate);
        entityManager.flush();
        entityManager.clear();

        Category updated = categoryService.getById(createdId, defaultStore.getId());
        assertThat(updated).isNotNull();
        assertThat(updated.getSortOrder()).isEqualTo(99);
        assertThat(updated.isVisible()).isFalse();
        assertThat(updated.getDescriptions().iterator().next().getName())
            .isEqualTo("Integration Category Updated");

        // 4. Delete via Service and verify removal from Repository
        categoryService.delete(updated);
        entityManager.flush();
        entityManager.clear();

        assertThat(categoryRepository.findById(createdId)).isEmpty();
    }
}
