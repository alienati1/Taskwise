package com.taskwise.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.SQLRestriction;

/** 用户(表名 "user" 为保留字,需加引号)。 */
@Entity
@Table(name = "\"user\"")
@SQLRestriction("DELETED_FLAG = false")
public class User extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "USER_ID")
    private Long userId;

    @Column(name = "USER_TYPE", nullable = false)
    private String userType;

    @Column(name = "USER_ACCOUNT_NAME", nullable = false)
    private String userAccountName;

    /** 只存哈希。 */
    @Column(name = "USER_PASSWORD", nullable = false)
    private String userPassword;

    @Column(name = "USER_FIRST_NAME")
    private String userFirstName;

    @Column(name = "USER_LAST_NAME")
    private String userLastName;

    @Column(name = "USER_NICKNAME")
    private String userNickname;

    @Column(name = "USER_GENDER")
    private String userGender;

    @Column(name = "USER_EMAIL")
    private String userEmail;

    @Column(name = "USER_PHONE_NO")
    private String userPhoneNo;

    @Column(name = "USER_ENABLED_FLAG", nullable = false)
    private boolean userEnabledFlag = true;

    @Column(name = "USER_ADMIN_FLAG", nullable = false)
    private boolean userAdminFlag = false;

    @Column(name = "DEP_ID")
    private Long depId;

    protected User() {
    }

    public User(String userType, String userAccountName, String userPasswordHash, Long depId) {
        this.userType = userType;
        this.userAccountName = userAccountName;
        this.userPassword = userPasswordHash;
        this.depId = depId;
    }

    public Long getUserId() {
        return userId;
    }

    public String getUserType() {
        return userType;
    }

    public void setUserType(String userType) {
        this.userType = userType;
    }

    public String getUserAccountName() {
        return userAccountName;
    }

    public void setUserAccountName(String userAccountName) {
        this.userAccountName = userAccountName;
    }

    public String getUserPassword() {
        return userPassword;
    }

    /** 参数必须是已哈希的密码。 */
    public void setUserPassword(String userPasswordHash) {
        this.userPassword = userPasswordHash;
    }

    public String getUserFirstName() {
        return userFirstName;
    }

    public void setUserFirstName(String userFirstName) {
        this.userFirstName = userFirstName;
    }

    public String getUserLastName() {
        return userLastName;
    }

    public void setUserLastName(String userLastName) {
        this.userLastName = userLastName;
    }

    public String getUserNickname() {
        return userNickname;
    }

    public void setUserNickname(String userNickname) {
        this.userNickname = userNickname;
    }

    public String getUserGender() {
        return userGender;
    }

    public void setUserGender(String userGender) {
        this.userGender = userGender;
    }

    public String getUserEmail() {
        return userEmail;
    }

    public void setUserEmail(String userEmail) {
        this.userEmail = userEmail;
    }

    public String getUserPhoneNo() {
        return userPhoneNo;
    }

    public void setUserPhoneNo(String userPhoneNo) {
        this.userPhoneNo = userPhoneNo;
    }

    public boolean isUserEnabledFlag() {
        return userEnabledFlag;
    }

    public void setUserEnabledFlag(boolean userEnabledFlag) {
        this.userEnabledFlag = userEnabledFlag;
    }

    public boolean isUserAdminFlag() {
        return userAdminFlag;
    }

    public void setUserAdminFlag(boolean userAdminFlag) {
        this.userAdminFlag = userAdminFlag;
    }

    public Long getDepId() {
        return depId;
    }

    public void setDepId(Long depId) {
        this.depId = depId;
    }
}
