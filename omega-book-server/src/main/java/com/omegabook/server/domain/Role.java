package com.omegabook.server.domain;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;

import com.omegabook.common.enums.Permission;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;

/** Vai trò = một tập quyền. Vai trò Quản trị ({@link #isAdmin()}) có mọi quyền và không sửa được. */
@Entity
@Table(name = "Role")
public class Role {

	public static final String ADMIN = "ADMIN";

	@Id
	@Column(name = "roleID")
	private String roleId;

	@Column(name = "name", nullable = false, columnDefinition = "nvarchar(100)")
	private String name;

	@Column(name = "description", columnDefinition = "nvarchar(500)")
	private String description;

	@Column(name = "isAdmin", nullable = false)
	private boolean admin;

	@ElementCollection(fetch = FetchType.EAGER)
	@CollectionTable(name = "RolePermission", joinColumns = @JoinColumn(name = "roleID"))
	@Enumerated(EnumType.STRING)
	@Column(name = "permission", nullable = false)
	private Set<Permission> permissions = new HashSet<>();

	protected Role() {
	}

	public static Role create(String roleId, String name, String description, Set<Permission> permissions) {
		Role role = new Role();
		role.roleId = roleId;
		role.update(name, description, permissions);
		return role;
	}

	public void update(String name, String description, Set<Permission> permissions) {
		this.name = name;
		this.description = description;
		this.permissions.clear();
		this.permissions.addAll(permissions);
	}

	public String getRoleId() {
		return roleId;
	}

	public String getName() {
		return name;
	}

	public String getDescription() {
		return description;
	}

	public boolean isAdmin() {
		return admin;
	}

	/** Quyền của vai trò; Quản trị trả về mọi quyền. */
	public Set<Permission> getPermissions() {
		if (admin) {
			return EnumSet.allOf(Permission.class);
		}
		// Theo thứ tự khai báo để thông báo lỗi, nhật ký luôn cùng một thứ tự.
		Set<Permission> result = EnumSet.noneOf(Permission.class);
		result.addAll(permissions);
		return result;
	}
}
