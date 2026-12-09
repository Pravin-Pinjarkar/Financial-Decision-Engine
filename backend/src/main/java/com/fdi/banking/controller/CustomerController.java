package com.fdi.banking.controller;

import com.fdi.banking.dto.*;
import com.fdi.banking.dto.RepaymentHistoryDTO;
import com.fdi.banking.model.*;
import com.fdi.banking.security.UserPrincipal;
import com.fdi.banking.service.*;
import com.fdi.banking.repository.*;
import com.finview.platform.model.FinviewRole;
import com.finview.platform.model.FinviewUserDocument;
import com.finview.platform.repository.FinviewUserRepository;
import com.finview.platform.security.BankContext;
import com.finview.platform.security.FinviewPrincipal;
import com.finview.platform.service.FinviewAuthService;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import java.util.*;

@RestController
@RequestMapping("/api/customers")
public class CustomerController {
    private static final Logger log = LoggerFactory.getLogger(CustomerController.class);
    private final CustomerRepository customers;
    private final LoanRepository loans;
    private final FinancialProfileRepository profiles;
    private final RepaymentHistoryRepository history;
    private final DigitalTwinService twin;
    private final RepaymentHistoryService repaymentHistoryService;
    private FinviewUserRepository finviewUsers;
    private FinviewAuthService finviewAuthService;

    @Autowired(required = false)
    public void setFinviewUserDependencies(
            @Autowired(required = false) FinviewUserRepository finviewUsers,
            @Autowired(required = false) FinviewAuthService finviewAuthService) {
        this.finviewUsers = finviewUsers;
        this.finviewAuthService = finviewAuthService;
    }

    public CustomerController(
            CustomerRepository c,
            LoanRepository l,
            FinancialProfileRepository p,
            RepaymentHistoryRepository h,
            DigitalTwinService t) {
        this(c, l, p, h, t, null);
    }

    @Autowired
    public CustomerController(
            CustomerRepository c,
            LoanRepository l,
            FinancialProfileRepository p,
            RepaymentHistoryRepository h,
            DigitalTwinService t,
            @Autowired(required = false) RepaymentHistoryService repaymentHistoryService) {
        this.customers = c;
        this.loans = l;
        this.profiles = p;
        this.history = h;
        this.twin = t;
        this.repaymentHistoryService = repaymentHistoryService;
    }

    @PreAuthorize("@authz.canAccessCustomer(#id)")
    @GetMapping("/{id}")
    public Customer customer(@PathVariable String id) {
        return customers.findById(id).orElseThrow();
    }

    @PreAuthorize("@authz.canAccessCustomer(#id)")
    @GetMapping("/{id}/loan")
    public Loan loan(@PathVariable String id) {
        return loans.findByCustomerId(id).orElse(null);
    }

    @PreAuthorize("@authz.canAccessCustomer(#id)")
    @GetMapping("/{id}/financial-profile")
    public FinancialProfile profile(@PathVariable String id) {
        return profiles.findByCustomerId(id).orElseThrow();
    }

    @PreAuthorize("hasRole('CUSTOMER')")
    @GetMapping("/{id}/repayment-history")
    public RepaymentHistoryDTO.RepaymentHistoryPageResponse repaymentHistory(
            @PathVariable String id,
            @RequestParam(required = false, defaultValue = "0") Integer page,
            @RequestParam(required = false, defaultValue = "20") Integer size,
            @RequestParam(required = false) String loanAccount,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String source,
            @AuthenticationPrincipal UserPrincipal principal) {
        if (repaymentHistoryService != null) {
            UserPrincipal resolved = principal != null ? principal : UserPrincipal.resolveCurrent();
            return repaymentHistoryService.getRepaymentHistoryForCustomer(id, resolved, page, size, loanAccount,
                    status, source);
        }
        return null;
    }

    @PreAuthorize("@authz.canAccessCustomer(#id)")
    @PostMapping("/{id}/onboarding")
    public FinancialTwin onboarding(@PathVariable String id, @Valid @RequestBody Requests.OnboardingRequest req) {
        return twin.saveOnboarding(id, req);
    }

    @PreAuthorize("hasRole('CUSTOMER')")
    @PostMapping("/me/onboarding")
    public FinancialTwin onboardingSelf(@Valid @RequestBody Requests.OnboardingRequest req) {
        FinviewPrincipal fp = BankContext.getCurrentPrincipal();
        UserPrincipal up = UserPrincipal.resolveCurrent();
        if (fp == null || !fp.isCustomer() || up == null || !up.isCustomer()) {
            throw new AccessDeniedException("Only authenticated CUSTOMER accounts can initialize their own Digital Twin.");
        }

        String resolvedCustomerId = fp.getLinkedCustomerId();
        if (resolvedCustomerId == null || resolvedCustomerId.isBlank()) {
            resolvedCustomerId = resolveOrProvisionCustomerIdForPrincipal(fp);
        } else {
            // Verify bank isolation if customer record already exists; never overwrite bankId
            customers.findById(resolvedCustomerId).ifPresent(c ->
                    BankContext.assertResourceBelongsToCurrentBank(c.getBankId(), "customer"));
        }

        if (resolvedCustomerId == null || resolvedCustomerId.isBlank()) {
            log.warn("[Onboarding] Unable to resolve customer identity for userId={} bankId={}", fp.getUserId(), fp.getBankId());
            throw new AccessDeniedException("Unable to verify unambiguous customer identity for this account.");
        }
        return twin.saveOnboarding(resolvedCustomerId, req);
    }

    private String resolveOrProvisionCustomerIdForPrincipal(FinviewPrincipal fp) {
        if (finviewUsers == null || fp.getUserId() == null || fp.getUserId().isBlank()) {
            return null;
        }
        FinviewUserDocument user = finviewUsers.findById(fp.getUserId()).orElse(null);
        if (user == null || user.getRole() != FinviewRole.CUSTOMER) {
            log.warn("[Onboarding] User lookup failed or non-customer role for userId={}", fp.getUserId());
            return null;
        }
        if (fp.getBankId() != null && user.getBankId() != null && !fp.getBankId().equalsIgnoreCase(user.getBankId())) {
            log.warn("[Onboarding] Bank mismatch between JWT ({}) and user record ({})", fp.getBankId(), user.getBankId());
            throw new AccessDeniedException("Cross-bank customer identity mismatch.");
        }
        String cid = user.getLinkedCustomerId();
        if (cid != null && !cid.isBlank()) {
            customers.findById(cid).ifPresent(c ->
                    BankContext.assertResourceBelongsToCurrentBank(c.getBankId(), "customer"));
            return cid;
        }
        if (finviewAuthService != null && user.getEmail() != null && !user.getEmail().isBlank()) {
            String provisioned = finviewAuthService.provisionBankingCustomer(
                    user.getBankId(), user.getEmail(), user.getDisplayName());
            if (provisioned != null && !provisioned.isBlank()) {
                user.setLinkedCustomerId(provisioned);
                finviewUsers.save(user);
                return provisioned;
            }
        }
        return null;
    }

    @PreAuthorize("@authz.canAccessCustomer(#id)")
    @GetMapping("/{id}/goals")
    public List<FinancialGoal> goals(@PathVariable String id) {
        return twin.getGoals(id);
    }

    @PreAuthorize("@authz.canAccessCustomer(#id)")
    @GetMapping("/{id}/onboarding-status")
    public Map<String, Object> onboardingStatus(@PathVariable String id) {
        Customer c = customers.findById(id).orElseThrow();
        return Map.of(
                "customerId", id,
                "onboardingCompleted", c.isOnboardingCompleted());
    }
}
