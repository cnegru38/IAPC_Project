package com.example.retrievalpre.controller;

import com.example.retrievalpre.filter.MetadataFilterService;
import com.example.retrievalpre.filter.InvalidMetadataFilterException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RetrievalControllerTest {
    private final VectorStore store=mock(VectorStore.class);
    private final RetrievalController controller=new RetrievalController(new MetadataFilterService(new ObjectMapper()),store,20);
    @Test void queryAndTypedFilterReachVectorStore() {
        when(store.similaritySearch(any(SearchRequest.class))).thenReturn(List.of());
        var response=controller.search("tomatoes","{\"field\":\"page\",\"op\":\"eq\",\"value\":1}");
        var request=ArgumentCaptor.forClass(SearchRequest.class);
        verify(store).similaritySearch(request.capture());
        assertEquals("tomatoes",request.getValue().getQuery());
        assertEquals(20,request.getValue().getTopK());
        assertNotNull(request.getValue().getFilterExpression());
        assertEquals(true,response.get("filtered"));
    }
    @Test void nullFilterUsesStandardFlow() {
        when(store.similaritySearch(any(SearchRequest.class))).thenReturn(List.of());
        controller.search("tomatoes",null);
        var request=ArgumentCaptor.forClass(SearchRequest.class);
        verify(store).similaritySearch(request.capture());
        assertNull(request.getValue().getFilterExpression());
    }
    @Test void invalidFilterNeverReachesDatabase() {
        assertThrows(InvalidMetadataFilterException.class,()->controller.search("tomatoes","{\"field\":\"password\",\"op\":\"eq\",\"value\":\"x\"}"));
        verifyNoInteractions(store);
    }
}
