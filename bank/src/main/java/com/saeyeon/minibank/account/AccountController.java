package com.saeyeon.minibank.account;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

@Controller
public class AccountController {
    private final AccountService accountService;
    private final AccountRepository accounts;
    private final TransactionRepository transactions;

    public AccountController(AccountService accountService, AccountRepository accounts,
                             TransactionRepository transactions) {
        this.accountService = accountService;
        this.accounts = accounts;
        this.transactions = transactions;
    }

    @PostMapping("/accounts")
    public String open(Authentication authentication) {
        return "redirect:/accounts/" + accountService.open(authentication.getName()).getId();
    }

    /** [실습용 취약점] IDOR, v1.2에서 수정 예정. 주소의 번호만 바꾸면 남의 계좌도 열린다. */
    @GetMapping("/accounts/{id}")
    public String detail(@PathVariable long id, @RequestParam(defaultValue = "") String keyword, Model model) {
        model.addAttribute("account", accounts.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND)));
        model.addAttribute("entries", transactions.search(id, keyword));
        model.addAttribute("keyword", keyword);
        return "account";
    }

    @GetMapping("/transfer")
    public String transferForm(@ModelAttribute("form") TransferForm form, Authentication authentication, Model model) {
        return transferPage(authentication, model);
    }

    @PostMapping("/transfer")
    public String transfer(@Valid @ModelAttribute("form") TransferForm form, BindingResult errors,
                           Authentication authentication, Model model) {
        if (!errors.hasErrors()) {
            try {
                accountService.transfer(form.getFromAccount(), form.getToAccount().strip(), form.getAmount(), form.getMemo());
                return "redirect:/?transferred";
            } catch (TransferException exception) {
                errors.reject("transfer", exception.getMessage());
            }
        }
        return transferPage(authentication, model);
    }

    private String transferPage(Authentication authentication, Model model) {
        model.addAttribute("accounts", accounts.findByMemberLoginIdOrderById(authentication.getName()));
        return "transfer";
    }

    @GetMapping("/admin/accounts")
    public String all(Model model) {
        model.addAttribute("accounts", accounts.findAllWithMember());
        return "accounts";
    }
}
