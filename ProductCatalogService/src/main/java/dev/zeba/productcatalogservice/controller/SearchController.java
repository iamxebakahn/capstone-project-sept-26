package dev.zeba.productcatalogservice.controller;
import dev.zeba.productcatalogservice.dto.ProductDto;
import dev.zeba.productcatalogservice.dto.SearchRequestDto;
import dev.zeba.productcatalogservice.mappers.ProductMapper;
import dev.zeba.productcatalogservice.service.SearchService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.web.PagedModel;
import org.springframework.web.bind.annotation.*;
import dev.zeba.productcatalogservice.dto.MeaningHitDto;
import dev.zeba.productcatalogservice.service.MeaningSearchService;

import java.util.List;

@RestController
@RequestMapping("/v1/products/search")
@RequiredArgsConstructor
public class SearchController {
    private final SearchService searchService;
    private final ProductMapper productMapper;
    private final MeaningSearchService meaningSearchService;

    @PostMapping
    public PagedModel<ProductDto> postSearch(@RequestBody SearchRequestDto searchRequestDto) {
        return new PagedModel<>(searchService.search(searchRequestDto)
                .map(productMapper::toDto));
    }

    @GetMapping
    public PagedModel<ProductDto> getSearch(SearchRequestDto searchRequestDto) {
        return new PagedModel<>(searchService.search(searchRequestDto)
                .map(productMapper::toDto));
    }


    @GetMapping("/meaning")
    public List<MeaningHitDto> meaning(@RequestParam String query) {
        return meaningSearchService.search(query, 5);
    }


}
