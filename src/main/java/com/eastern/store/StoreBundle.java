package com.eastern.store;

import lombok.Getter;
import lombok.Setter;

import java.util.List;


@Getter
@Setter
public class StoreBundle {
    private String id;
    private String name;
    private String version;
    private String author;
    private String description;

    private String type;
    private String md5;
    private long size;
    private long downloads;
    private boolean hasIcon;
    private long updateAt;


    public static class ListResponse {
        public int code;
        public ListData data;
    }

    public static class ListData {
        public List<StoreBundle> bundles;
    }

    public boolean isResource() {
        return "resource".equalsIgnoreCase(type);
    }
}
