package com.example.cryptotracker;

import androidx.annotation.NonNull;

/**
 * Bản ghi danh mục đầu tư đồng bộ với bảng public.portfolios trên Supabase PostgreSQL.
 */
public class Portfolio {
    public static final long ALL_PORTFOLIOS_ID = -1L;

    private final long id;
    private final String name;
    private final String description;
    private final boolean isDefault;
    private final String createdAt;
    private final String updatedAt;

    public Portfolio(long id,
                     @NonNull String name,
                     @NonNull String description,
                     boolean isDefault,
                     @NonNull String createdAt,
                     @NonNull String updatedAt) {
        this.id = id;
        this.name = name.trim().isEmpty() ? "Danh mục chính" : name.trim();
        this.description = description.trim();
        this.isDefault = isDefault;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public long getId() {
        return id;
    }

    @NonNull
    public String getName() {
        return name;
    }

    @NonNull
    public String getDescription() {
        return description;
    }

    public boolean isDefault() {
        return isDefault;
    }

    @NonNull
    public String getCreatedAt() {
        return createdAt;
    }

    @NonNull
    public String getUpdatedAt() {
        return updatedAt;
    }
}
