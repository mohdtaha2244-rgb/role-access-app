package com.taha.roleaccess;

import java.util.Set;

public record Role(long id, String name, String description, boolean isProtected, Set<Permission> permissions) {
}
