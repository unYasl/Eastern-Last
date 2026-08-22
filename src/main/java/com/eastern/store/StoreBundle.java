package com.eastern.store;

import lombok.Getter;
import lombok.Setter;

import java.util.List;

/**
 * 商店条目（服务端 /api/store/list 的数据结构）。
 */
@Getter
@Setter
public class StoreBundle {
    private String id;
    private String name;
    private String version;
    private String author;
    private String description;
    /** config = 模块配置包；resource = 资源包（背景等文件） */
    private String type;
    private String md5;
    private long size;
    private long downloads;
    private boolean hasIcon;
    private long updateAt;

    /** 列表响应包装：{ code, data: { bundles: [...] } } */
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
