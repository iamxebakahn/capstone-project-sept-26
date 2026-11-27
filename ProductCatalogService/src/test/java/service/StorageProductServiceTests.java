package service;

import dev.zeba.productcatalogservice.dto.CategoryDto;
import dev.zeba.productcatalogservice.dto.ProductDto;
import dev.zeba.productcatalogservice.mappers.ProductMapper;
import dev.zeba.productcatalogservice.model.Category;
import dev.zeba.productcatalogservice.model.Product;
import dev.zeba.productcatalogservice.model.enums.State;
import dev.zeba.productcatalogservice.repository.CategoryRepository;
import dev.zeba.productcatalogservice.repository.ProductRepository;
import dev.zeba.productcatalogservice.service.StorageProductService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

//repositories are mocked, so no database is needed: the PATCH flow never leaves this class
@ExtendWith(MockitoExtension.class)//to write mocks need to enable this
//“service in isolation, mapper mocked”
public class StorageProductServiceTests {
    @Mock//tells JUnit frameork to not autowire original framework, create empty obj w/o any cod
    private ProductRepository productRepository; //since its mocked, doesnt have save func written in it
    @Mock
    private ProductMapper productMapper;
    @Mock
    private CategoryRepository categoryRepository;
    //class being tested has to have real obj

    @InjectMocks //insert mock objs into real obj
    private StorageProductService service;

    @Test
    void createProduct_clientSendsAnId_savesWithoutItAndWithDates() {
        ProductDto input = new ProductDto();
        input.setId(UUID.randomUUID());
        input.setName("Mascara");

        Product product = new Product();
        // product.setId(dto.getId());
        product.setName("Mascara");
        product.setCategory(new Category());
        //mock mapper.toEntity and repo.save

        when(productRepository.save(any(Product.class)))
                .thenAnswer(call -> call.getArgument(0)); //returns dummy value after mocking :stubs

        when(productMapper.toEntity(any(ProductDto.class)))
                .thenReturn(product); //returns dummy value after mocking :stubs

        Product result = service.createProduct(input);

        assertThat(result.getName()).isEqualTo("Mascara");

        ArgumentCaptor<Product> captor = ArgumentCaptor.forClass(Product.class); //argument capture: tracks obj even after func call
        verify(productRepository).save(captor.capture());  // verifying if call has been made or not
        assertThat(captor.getValue().getId()).isNull();
        assertThat(captor.getValue().getCreatedAt()).isNotNull();
        assertThat(captor.getValue().getLastUpdatedAt()).isNotNull();

        // Unit tests : write test cases without getting influenced by call
        // integration tests - E2E don't mock the externals calls

        // search product - catch minPrice maxPrice bug

    }

    @Test
    void getProductById_activeProductExists_returnsIt() {
        // Arrange: the fake repo "finds" an ACTIVE product for this id
        UUID id = UUID.randomUUID();
        Product product = new Product();
        product.setId(id);
        product.setName("Mascara");
        when(productRepository.findByIdAndState(id, State.ACTIVE))
                .thenReturn(Optional.of(product)); //stub

        // Act
        Product result = service.getProductById(id);

        // Assert: we got the very same object back, and the lookup used ACTIVE
        assertThat(result).isSameAs(product);
        verify(productRepository).findByIdAndState(id, State.ACTIVE);
    }

    @Test
    void getProductById_noActiveProduct_returnsNull() {
        // Arrange: the fake repo finds nothing (missing OR inactive, same thing to the service)
        UUID id = UUID.randomUUID();
        when(productRepository.findByIdAndState(id, State.ACTIVE))
                .thenReturn(Optional.empty());

        // Act
        Product result = service.getProductById(id);

        // Assert: null comes back, and nobody used a state-blind lookup
        assertThat(result).isNull();
        verify(productRepository).findByIdAndState(id, State.ACTIVE);
        verify(productRepository, never()).findById(any());
    }


    @Test
    void createProduct_validDto_savesProductAsActive() {
        // Arrange: mapper hands back a product with no state; repo "saves" by echoing it back
        ProductDto input = new ProductDto();
        input.setName("Mascara");

        Product mapped = new Product();
        mapped.setName("Mascara"); // no category on purpose: this test is only about state
        when(productMapper.toEntity(input)).thenReturn(mapped);
        when(productRepository.save(any(Product.class)))
                .thenAnswer(call -> call.getArgument(0));

        // Act
        Product result = service.createProduct(input);

        // Assert: what was saved, and what came back, are ACTIVE
        ArgumentCaptor<Product> captor = ArgumentCaptor.forClass(Product.class);
        verify(productRepository).save(captor.capture());
        assertThat(captor.getValue().getState()).isEqualTo(State.ACTIVE);
        assertThat(result.getState()).isEqualTo(State.ACTIVE);
    }

    @Test
    void createProduct_newCategoryName_savesCategoryAsActive() {
        // Arrange: the mapper gives back a product whose category is named "beauty"
        ProductDto input = new ProductDto();
        input.setName("Mascara");

        Category category = new Category();
        category.setName("beauty");
        category.setDescription("makeup");

        Product mapped = new Product();
        mapped.setName("Mascara");
        mapped.setCategory(category);

        when(productMapper.toEntity(input)).thenReturn(mapped);
        when(categoryRepository.findByName("beauty")).thenReturn(Optional.empty()); // not in DB yet
        when(productRepository.save(any(Product.class)))
                .thenAnswer(call -> call.getArgument(0));

        // Act
        service.createProduct(input);

        // Assert: the category inside the saved product was built correctly
        ArgumentCaptor<Product> captor = ArgumentCaptor.forClass(Product.class);
        verify(productRepository).save(captor.capture());
        Category savedCategory = captor.getValue().getCategory();

        assertThat(savedCategory).isNotNull();
        assertThat(savedCategory.getName()).isEqualTo("beauty");
        assertThat(savedCategory.getState()).isEqualTo(State.ACTIVE);
        assertThat(savedCategory.getCreatedAt()).isNotNull();
        assertThat(savedCategory.getLastUpdatedAt()).isNotNull();
        verify(categoryRepository, never()).save(any(Category.class));
    }

    @Test
    void createProduct_existingCategoryName_reusesTheStoredCategory() {
        // Arrange: the mapper gives a category named "beauty", and the DB already has one
        ProductDto input = new ProductDto();
        input.setName("Mascara");

        Category incoming = new Category();
        incoming.setName("beauty");

        Category stored = new Category();
        stored.setId(UUID.randomUUID());
        stored.setName("beauty");
        stored.setDescription("makeup");
        stored.setState(State.ACTIVE);

        Product mapped = new Product();
        mapped.setName("Mascara");
        mapped.setCategory(incoming);

        when(productMapper.toEntity(input)).thenReturn(mapped);
        when(categoryRepository.findByName("beauty")).thenReturn(Optional.of(stored));
        when(productRepository.save(any(Product.class)))
                .thenAnswer(call -> call.getArgument(0));

        // Act
        service.createProduct(input);

        // Assert: the product carries the stored category itself, not a new copy
        ArgumentCaptor<Product> captor = ArgumentCaptor.forClass(Product.class);
        verify(productRepository).save(captor.capture());
        Category savedCategory = captor.getValue().getCategory();

        assertThat(savedCategory).isSameAs(stored);
        assertThat(savedCategory.getId()).isNotNull();
        verify(categoryRepository, never()).save(any(Category.class));
    }

    @Test
    void createProduct_existingCategoryWithNewDescription_updatesTheStoredDescription() {
        // Arrange: DB has "beauty" described as "makeup"; the request sends a new description
        ProductDto input = new ProductDto();
        input.setName("Mascara");

        Category incoming = new Category();
        incoming.setName("beauty");
        incoming.setDescription("new description");

        Category stored = new Category();
        stored.setId(UUID.randomUUID());
        stored.setName("beauty");
        stored.setDescription("makeup");
        stored.setState(State.ACTIVE);

        Product mapped = new Product();
        mapped.setName("Mascara");
        mapped.setCategory(incoming);

        when(productMapper.toEntity(input)).thenReturn(mapped);
        when(categoryRepository.findByName("beauty")).thenReturn(Optional.of(stored));
        when(productRepository.save(any(Product.class)))
                .thenAnswer(call -> call.getArgument(0));

        // Act
        service.createProduct(input);

        // Assert: the stored row itself now carries the new description
        assertThat(stored.getDescription()).isEqualTo("new description");
    }

    @Test
    void createProduct_existingCategoryWithoutDescription_keepsTheStoredDescription() {
        // Arrange: DB has "beauty" described as "makeup"; the request sends NO description
        ProductDto input = new ProductDto();
        input.setName("Mascara");

        Category incoming = new Category();
        incoming.setName("beauty"); // description left null on purpose

        Category stored = new Category();
        stored.setId(UUID.randomUUID());
        stored.setName("beauty");
        stored.setDescription("makeup");
        stored.setState(State.ACTIVE);

        Product mapped = new Product();
        mapped.setName("Mascara");
        mapped.setCategory(incoming);

        when(productMapper.toEntity(input)).thenReturn(mapped);
        when(categoryRepository.findByName("beauty")).thenReturn(Optional.of(stored));
        when(productRepository.save(any(Product.class)))
                .thenAnswer(call -> call.getArgument(0));

        // Act
        service.createProduct(input);

        // Assert: the old description survives
        assertThat(stored.getDescription()).isEqualTo("makeup");
    }

    @Test
    void createProduct_noCategory_savesProductWithoutOne() {
        // Arrange: the mapper returns a product that has no category at all
        ProductDto input = new ProductDto();
        input.setName("Mascara");

        Product mapped = new Product();
        mapped.setName("Mascara"); // category left null on purpose

        when(productMapper.toEntity(input)).thenReturn(mapped);
        when(productRepository.save(any(Product.class)))
                .thenAnswer(call -> call.getArgument(0));

        // Act
        service.createProduct(input);

        // Assert: saved without a category, and no category lookup was attempted
        ArgumentCaptor<Product> captor = ArgumentCaptor.forClass(Product.class);
        verify(productRepository).save(captor.capture());
        assertThat(captor.getValue().getCategory()).isNull();
        verify(categoryRepository, never()).findByName(any());
    }

    @Test
    void createProduct_categoryWithoutName_savesProductWithoutCategory() {
        // Arrange: the category has a description but NO name
        ProductDto input = new ProductDto();
        input.setName("Mascara");

        Category nameless = new Category();
        nameless.setDescription("a description but no name");

        Product mapped = new Product();
        mapped.setName("Mascara");
        mapped.setCategory(nameless);

        when(productMapper.toEntity(input)).thenReturn(mapped);
        when(productRepository.save(any(Product.class)))
                .thenAnswer(call -> call.getArgument(0));

        // Act
        service.createProduct(input);

        // Assert: the nameless category is dropped, and no lookup was attempted
        ArgumentCaptor<Product> captor = ArgumentCaptor.forClass(Product.class);
        verify(productRepository).save(captor.capture());
        assertThat(captor.getValue().getCategory()).isNull();
        verify(categoryRepository, never()).findByName(any());
    }

    @Test
    void deleteProdcutById_activeProduct_marksItInactiveAndReturnsTrue() {
        // Arrange: an ACTIVE product, last updated long ago
        UUID id = UUID.randomUUID();
        Date longAgo = new Date(1_700_000_000_000L);

        Product product = new Product();
        product.setId(id);
        product.setState(State.ACTIVE);
        product.setLastUpdatedAt(longAgo);

        when(productRepository.findByIdAndState(id, State.ACTIVE)).thenReturn(Optional.of(product));

        // Act
        boolean result = service.deleteProdcutById(id);

        // Assert: soft-deleted, timestamp refreshed, and saved
        assertThat(result).isTrue();
        assertThat(product.getState()).isEqualTo(State.INACTIVE);
        assertThat(product.getLastUpdatedAt()).isAfter(longAgo);
        verify(productRepository).save(product);
    }

    @Test
    void deleteProdcutById_unknownId_returnsFalseAndSavesNothing() {
        // Arrange: the fake repo finds nothing for this id
        UUID id = UUID.randomUUID();
        when(productRepository.findByIdAndState(id, State.ACTIVE)).thenReturn(Optional.empty());

        // Act
        boolean result = service.deleteProdcutById(id);

        // Assert: false comes back, and nothing was written
        assertThat(result).isFalse();
        verify(productRepository, never()).save(any(Product.class));
    }

    @Test
    void deleteProdcutById_alreadyInactiveProduct_returnsFalseAndSavesNothing() {
        // Arrange: an INACTIVE row is hidden by the ACTIVE-only lookup, so the repo returns empty
        UUID id = UUID.randomUUID();
        when(productRepository.findByIdAndState(id, State.ACTIVE))
                .thenReturn(Optional.empty());

        // Act
        boolean result = service.deleteProdcutById(id);

        // Assert: treated as "not found", looked up the ACTIVE-only way, nothing written
        assertThat(result).isFalse();
        verify(productRepository).findByIdAndState(id, State.ACTIVE);
        verify(productRepository, never()).save(any(Product.class));
    }

    @Test
    void deleteProdcutById_activeProduct_neverRemovesTheRowFromTheDatabase() {
        // Arrange: an ACTIVE product exists
        UUID id = UUID.randomUUID();
        Product product = new Product();
        product.setId(id);
        product.setState(State.ACTIVE);
        when(productRepository.findByIdAndState(id, State.ACTIVE))
                .thenReturn(Optional.of(product));

        // Act
        service.deleteProdcutById(id);

        // Assert: soft delete only, so no hard-delete method was ever called
        verify(productRepository, never()).delete(any(Product.class));
        verify(productRepository, never()).deleteById(any());
    }

    @Test
    void replaceProduct_activeProduct_replacesAllFieldsAndSaves() {
        // Arrange: an existing ACTIVE product, and a full replacement
        UUID id = UUID.randomUUID();
        Date longAgo = new Date(1_700_000_000_000L);

        Product existing = new Product();
        existing.setId(id);
        existing.setName("Mascara");
        existing.setDescription("Volumising mascara");
        existing.setPrice(new BigDecimal("9.99"));
        existing.setImageUrl("https://cdn.shopnest/mascara.png");
        existing.setState(State.ACTIVE);
        existing.setLastUpdatedAt(longAgo);

        ProductDto replacement = new ProductDto();
        replacement.setName("Mascara XL");
        replacement.setDescription("Extra volume");
        replacement.setPrice(new BigDecimal("12.99"));
        replacement.setImageUrl("https://cdn.shopnest/mascara-xl.png");

        when(productRepository.findByIdAndState(id, State.ACTIVE))
                .thenReturn(Optional.of(existing));
        when(productRepository.save(any(Product.class)))
                .thenAnswer(call -> call.getArgument(0));

        // Act
        Product result = service.replaceProduct(id, replacement);

        // Assert: every field is replaced, the timestamp moved, and it was saved
        assertThat(result.getName()).isEqualTo("Mascara XL");
        assertThat(result.getDescription()).isEqualTo("Extra volume");
        assertThat(result.getPrice()).isEqualByComparingTo("12.99");
        assertThat(result.getImageUrl()).isEqualTo("https://cdn.shopnest/mascara-xl.png");
        assertThat(result.getLastUpdatedAt()).isAfter(longAgo);
        verify(productRepository).save(existing);
    }

    @Test
    void replaceProduct_noActiveProduct_returnsNullAndSavesNothing() {
        // Arrange: the ACTIVE-only lookup finds nothing (missing OR inactive)
        UUID id = UUID.randomUUID();
        ProductDto replacement = new ProductDto();
        replacement.setName("Mascara XL");

        when(productRepository.findByIdAndState(id, State.ACTIVE))
                .thenReturn(Optional.empty());

        // Act
        Product result = service.replaceProduct(id, replacement);

        // Assert: "not found", looked up the ACTIVE-only way, nothing written
        assertThat(result).isNull();
        verify(productRepository).findByIdAndState(id, State.ACTIVE);
        verify(productRepository, never()).save(any(Product.class));
    }

    @Test
    void replaceProduct_noCategorySent_keepsTheExistingCategory() {
        // Arrange: the product sits in "beauty"; the replacement has no category at all
        UUID id = UUID.randomUUID();

        Category beauty = new Category();
        beauty.setId(UUID.randomUUID());
        beauty.setName("beauty");
        beauty.setDescription("makeup");

        Product existing = new Product();
        existing.setId(id);
        existing.setName("Mascara");
        existing.setState(State.ACTIVE);
        existing.setCategory(beauty);

        ProductDto replacement = new ProductDto();
        replacement.setName("Mascara XL"); // no category on purpose

        when(productRepository.findByIdAndState(id, State.ACTIVE))
                .thenReturn(Optional.of(existing));
        when(productRepository.save(any(Product.class)))
                .thenAnswer(call -> call.getArgument(0));

        // Act
        Product result = service.replaceProduct(id, replacement);

        // Assert: still in the very same category, and no category lookup happened
        assertThat(result.getCategory()).isSameAs(beauty);
        verify(categoryRepository, never()).findByName(any());
    }

    @Test
    void replaceProduct_existingOtherCategory_switchesToTheStoredCategory() {
        // Arrange: the product is in "beauty"; the PUT names "electronics", which already exists
        UUID id = UUID.randomUUID();

        Category beauty = new Category();
        beauty.setId(UUID.randomUUID());
        beauty.setName("beauty");

        Category electronics = new Category();
        electronics.setId(UUID.randomUUID());
        electronics.setName("electronics");
        electronics.setDescription("gadgets");

        Product existing = new Product();
        existing.setId(id);
        existing.setName("Mascara");
        existing.setState(State.ACTIVE);
        existing.setCategory(beauty);

        CategoryDto categoryDto = new CategoryDto();
        categoryDto.setName("electronics");
        ProductDto replacement = new ProductDto();
        replacement.setName("Mascara XL");
        replacement.setCategoryDto(categoryDto);

        when(productRepository.findByIdAndState(id, State.ACTIVE))
                .thenReturn(Optional.of(existing));
        when(categoryRepository.findByName("electronics"))
                .thenReturn(Optional.of(electronics));
        when(productRepository.save(any(Product.class)))
                .thenAnswer(call -> call.getArgument(0));

        // Act
        Product result = service.replaceProduct(id, replacement);

        // Assert: now in the stored "electronics" row, and no category was saved separately
        assertThat(result.getCategory()).isSameAs(electronics);
        verify(categoryRepository, never()).save(any(Category.class));
    }

    @Test
    void replaceProduct_newCategoryName_createsTheCategoryAsActive() {
        // Arrange: the PUT names "toys", which is not in the DB yet
        UUID id = UUID.randomUUID();

        Product existing = new Product();
        existing.setId(id);
        existing.setName("Mascara");
        existing.setState(State.ACTIVE);

        CategoryDto categoryDto = new CategoryDto();
        categoryDto.setName("toys");
        categoryDto.setDescription("fun");
        ProductDto replacement = new ProductDto();
        replacement.setName("Mascara XL");
        replacement.setCategoryDto(categoryDto);

        when(productRepository.findByIdAndState(id, State.ACTIVE))
                .thenReturn(Optional.of(existing));
        when(categoryRepository.findByName("toys")).thenReturn(Optional.empty());
        when(productRepository.save(any(Product.class)))
                .thenAnswer(call -> call.getArgument(0));

        // Act
        Product result = service.replaceProduct(id, replacement);

        // Assert: a new ACTIVE category with dates, attached to the product, not saved on its own
        Category created = result.getCategory();
        assertThat(created).isNotNull();
        assertThat(created.getName()).isEqualTo("toys");
        assertThat(created.getDescription()).isEqualTo("fun");
        assertThat(created.getState()).isEqualTo(State.ACTIVE);
        assertThat(created.getCreatedAt()).isNotNull();
        verify(categoryRepository, never()).save(any(Category.class));
    }

    @Test
    void replaceProduct_categoryWithoutName_keepsTheExistingCategory() {
        // Arrange: the product sits in "beauty"; the PUT sends a category with NO name
        UUID id = UUID.randomUUID();

        Category beauty = new Category();
        beauty.setId(UUID.randomUUID());
        beauty.setName("beauty");

        Product existing = new Product();
        existing.setId(id);
        existing.setName("Mascara");
        existing.setState(State.ACTIVE);
        existing.setCategory(beauty);

        CategoryDto nameless = new CategoryDto();
        nameless.setDescription("a description but no name");
        ProductDto replacement = new ProductDto();
        replacement.setName("Mascara XL");
        replacement.setCategoryDto(nameless);

        when(productRepository.findByIdAndState(id, State.ACTIVE))
                .thenReturn(Optional.of(existing));
        when(productRepository.save(any(Product.class)))
                .thenAnswer(call -> call.getArgument(0));

        // Act
        Product result = service.replaceProduct(id, replacement);

        // Assert: nothing changed category-wise, and no lookup was attempted
        assertThat(result.getCategory()).isSameAs(beauty);
        verify(categoryRepository, never()).findByName(any());
    }

    @Test
    void replaceProduct_onlyNameSent_clearsTheOtherFields() {
        // Arrange: a fully filled product, and a PUT that sends only a new name
        UUID id = UUID.randomUUID();

        Product existing = new Product();
        existing.setId(id);
        existing.setName("Mascara");
        existing.setDescription("Volumising mascara");
        existing.setPrice(new BigDecimal("9.99"));
        existing.setImageUrl("https://cdn.shopnest/mascara.png");
        existing.setState(State.ACTIVE);

        ProductDto replacement = new ProductDto();
        replacement.setName("Mascara XL"); // nothing else sent on purpose

        when(productRepository.findByIdAndState(id, State.ACTIVE))
                .thenReturn(Optional.of(existing));
        when(productRepository.save(any(Product.class)))
                .thenAnswer(call -> call.getArgument(0));

        // Act
        Product result = service.replaceProduct(id, replacement);

        // Assert: PUT replaces everything, so the unsent fields are now empty
        assertThat(result.getName()).isEqualTo("Mascara XL");
        assertThat(result.getDescription()).isNull();
        assertThat(result.getPrice()).isNull();
        assertThat(result.getImageUrl()).isNull();
    }

    @Test
    void replaceProduct_dtoCarriesAnotherId_idCreatedAtAndStateStayUntouched() {
        // Arrange: the PUT body claims a different id than the product being replaced
        UUID id = UUID.randomUUID();
        UUID otherId = UUID.randomUUID();
        Date createdAt = new Date(1_700_000_000_000L);

        Product existing = new Product();
        existing.setId(id);
        existing.setName("Mascara");
        existing.setState(State.ACTIVE);
        existing.setCreatedAt(createdAt);

        ProductDto replacement = new ProductDto();
        replacement.setId(otherId);
        replacement.setName("Mascara XL");

        when(productRepository.findByIdAndState(id, State.ACTIVE))
                .thenReturn(Optional.of(existing));
        when(productRepository.save(any(Product.class)))
                .thenAnswer(call -> call.getArgument(0));

        // Act
        Product result = service.replaceProduct(id, replacement);

        // Assert: the identity and audit fields are exactly as before
        assertThat(result.getId()).isEqualTo(id);
        assertThat(result.getCreatedAt()).isEqualTo(createdAt);
        assertThat(result.getState()).isEqualTo(State.ACTIVE);
    }

    @Test
    void patchProduct_activeProduct_appliesPatchRefreshesDateAndSaves() {
        // Arrange: an ACTIVE product last updated long ago, and a small patch
        UUID id = UUID.randomUUID();
        Date longAgo = new Date(1_700_000_000_000L);

        Product existing = new Product();
        existing.setId(id);
        existing.setState(State.ACTIVE);
        existing.setLastUpdatedAt(longAgo);

        ProductDto patch = new ProductDto();
        patch.setName("Mascara XL");

        when(productRepository.findByIdAndState(id, State.ACTIVE))
                .thenReturn(Optional.of(existing));
        when(productRepository.save(any(Product.class)))
                .thenAnswer(call -> call.getArgument(0));

        // Act
        Product result = service.patchProduct(id, patch);

        // Assert: patch handed to the mapper, timestamp refreshed, product saved
        verify(productMapper).applyPatch(existing, patch);
        assertThat(result.getLastUpdatedAt()).isAfter(longAgo);
        verify(productRepository).save(existing);
    }

    @Test
    void patchProduct_noCategoryDto_keepsTheExistingCategory() {
        // Arrange: the product sits in "beauty"; the patch has no category at all
        UUID id = UUID.randomUUID();

        Category beauty = new Category();
        beauty.setId(UUID.randomUUID());
        beauty.setName("beauty");

        Product existing = new Product();
        existing.setId(id);
        existing.setState(State.ACTIVE);
        existing.setCategory(beauty);

        ProductDto patch = new ProductDto();
        patch.setName("Mascara XL"); // no categoryDto on purpose

        when(productRepository.findByIdAndState(id, State.ACTIVE))
                .thenReturn(Optional.of(existing));
        when(productRepository.save(any(Product.class)))
                .thenAnswer(call -> call.getArgument(0));

        // Act
        Product result = service.patchProduct(id, patch);

        // Assert: still in the very same category, and no category lookup happened
        assertThat(result.getCategory()).isSameAs(beauty);
        verify(categoryRepository, never()).findByName(any());
    }

    @Test
    void getAllProducts_productsExist_returnsWhatTheRepositoryReturns() {
        // Arrange: the fake repo holds two products
        Product mascara = new Product();
        mascara.setName("Mascara");
        Product lamp = new Product();
        lamp.setName("Lamp");

        when(productRepository.findAllProducts(State.ACTIVE)).thenReturn(List.of(mascara, lamp));

        // Act
        List<Product> result = service.getAllProducts();

        // Assert: the same two products, in the same order
        assertThat(result).containsExactly(mascara, lamp);
    }

    @Test
    void getProductsInPriceRange_bothBoundsGiven_passesThemToTheRepository() {
        // Arrange: a price band 100..300, page 0 with 10 items per page
        BigDecimal min = new BigDecimal("100");
        BigDecimal max = new BigDecimal("300");
        Pageable pageable = PageRequest.of(0, 10);

        Product lamp = new Product();
        lamp.setName("Lamp");
        Page<Product> repoPage = new PageImpl<>(List.of(lamp));

        when(productRepository.findByPriceBetweenAndState(min, max, State.ACTIVE, pageable))
                .thenReturn(repoPage);

        // Act
        Page<Product> result = service.getProductsInPriceRange(min, max, pageable);

        // Assert: the repository's page comes back, asked for with exactly these arguments
        assertThat(result).isSameAs(repoPage);
        verify(productRepository).findByPriceBetweenAndState(min, max, State.ACTIVE, pageable);
    }

    @Test
    void getProductsInPriceRange_noMinPrice_usesZeroAsTheLowerBound() {
        // Arrange: only a maximum is given; the repo is stubbed to answer ONLY for min = 0
        BigDecimal max = new BigDecimal("300");
        Pageable pageable = PageRequest.of(0, 10);
        Page<Product> repoPage = new PageImpl<>(List.of(new Product()));

        when(productRepository.findByPriceBetweenAndState(BigDecimal.ZERO, max, State.ACTIVE, pageable))
                .thenReturn(repoPage);

        // Act: the caller passes null as the minimum
        Page<Product> result = service.getProductsInPriceRange(null, max, pageable);

        // Assert: we got the repo's page, which only happens if the service sent 0 as the minimum
        assertThat(result).isSameAs(repoPage);
    }

    @Test
    void getProductsInPriceRange_noMaxPrice_usesTheLargestStorablePriceAsTheUpperBound() {
        // Arrange: only a minimum is given; the repo answers ONLY for the largest storable price as max
        BigDecimal min = new BigDecimal("100");
        BigDecimal largestPrice = new BigDecimal("9999999999999999.999");
        Pageable pageable = PageRequest.of(0, 10);
        Page<Product> repoPage = new PageImpl<>(List.of(new Product()));

        when(productRepository.findByPriceBetweenAndState(min, largestPrice, State.ACTIVE, pageable))
                .thenReturn(repoPage);

        // Act: the caller passes null as the maximum
        Page<Product> result = service.getProductsInPriceRange(min, null, pageable);

        // Assert: the stub only matches if the service filled in the upper bound
        assertThat(result).isSameAs(repoPage);
    }

    @Test
    void getProductsInPriceRange_noBoundsAtAll_usesZeroAndTheLargestStorablePrice() {
        // Arrange: the repo answers ONLY for min = 0 and max = largest storable price
        BigDecimal largestPrice = new BigDecimal("9999999999999999.999");
        Pageable pageable = PageRequest.of(0, 10);
        Page<Product> repoPage = new PageImpl<>(List.of(new Product()));

        when(productRepository.findByPriceBetweenAndState(BigDecimal.ZERO, largestPrice, State.ACTIVE, pageable))
                .thenReturn(repoPage);

        // Act: the caller passes null for both bounds
        Page<Product> result = service.getProductsInPriceRange(null, null, pageable);

        // Assert: both defaults were applied together
        assertThat(result).isSameAs(repoPage);
    }

    @Test
    void getProductsInPriceRange_minAboveMax_returnsAnEmptyPageWithoutThrowingOrSwapping() {
        // Arrange: an impossible range, min 500 and max 100
        BigDecimal min = new BigDecimal("500");
        BigDecimal max = new BigDecimal("100");
        //if (min.compareTo(max) > 0) throw new IllegalArgumentException("min must not exceed max");
        Pageable pageable = PageRequest.of(0, 10);

        when(productRepository.findByPriceBetweenAndState(min, max, State.ACTIVE, pageable))
                .thenReturn(Page.empty(pageable));

        // Act: must not throw
        Page<Product> result = service.getProductsInPriceRange(min, max, pageable);

        // Assert: an empty page, and the bounds went to the repository exactly as given
        assertThat(result.getContent()).isEmpty();
        verify(productRepository).findByPriceBetweenAndState(min, max, State.ACTIVE, pageable);
    }

    @Test
    void getAllProducts_noProducts_returnsAnEmptyListNotNull() {
        // Arrange: the fake repo has nothing
        when(productRepository.findAllProducts(State.ACTIVE)).thenReturn(List.of());

        // Act
        List<Product> result = service.getAllProducts();

        // Assert: an empty list, not null
        assertThat(result).isNotNull().isEmpty();
    }
}
