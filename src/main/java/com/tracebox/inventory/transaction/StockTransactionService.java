package com.tracebox.inventory.transaction;

import com.tracebox.inventory.common.exception.ResourceNotFoundException;
import com.tracebox.inventory.common.response.PageResponse;
import com.tracebox.inventory.item.ItemRepository;
import com.tracebox.inventory.transaction.dto.StockTransactionResponse;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StockTransactionService {

    private final StockTransactionRepository transactionRepository;
    private final ItemRepository itemRepository;
    private final StockTransactionMapper mapper;

    public StockTransactionService(StockTransactionRepository transactionRepository,
                                   ItemRepository itemRepository,
                                   StockTransactionMapper mapper) {
        this.transactionRepository = transactionRepository;
        this.itemRepository = itemRepository;
        this.mapper = mapper;
    }

    /** Ledger of applied stock changes for one item. */
    @Transactional(readOnly = true)
    public PageResponse<StockTransactionResponse> listForItem(Long itemId, Pageable pageable) {
        if (!itemRepository.existsById(itemId)) {
            throw ResourceNotFoundException.of("Item", itemId);
        }
        return PageResponse.from(transactionRepository.findByItemId(itemId, pageable).map(mapper::toResponse));
    }
}
