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
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** 계좌 개설, 조회, 관리. 돈이 움직이는 거래는 TradeController에 있다. */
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

    @GetMapping("/accounts/new")
    public String openForm(@ModelAttribute("form") OpenForm form) {
        return "open";
    }

    @PostMapping("/accounts")
    public String open(@Valid @ModelAttribute("form") OpenForm form, BindingResult errors,
                       Authentication authentication) {
        if (!form.getPin().equals(form.getPinConfirm())) {
            errors.rejectValue("pinConfirm", "mismatch", "계좌 비밀번호가 서로 다릅니다.");
        }
        if (errors.hasErrors()) return "open";
        try {
            Account account = accountService.open(
                    authentication.getName(), form.getPassword(), form.getAlias(), form.getPin());
            return "redirect:/accounts/" + account.getId() + "?opened";
        } catch (BankingException exception) {
            errors.rejectValue("password", "wrong", exception.getMessage());
            return "open";
        }
    }

    /** [실습용 취약점] IDOR, v1.2에서 수정 예정. 주소의 번호만 바꾸면 남의 계좌도 열린다. */
    @GetMapping("/accounts/{id}")
    public String detail(@PathVariable long id, @RequestParam(defaultValue = "") String keyword,
                         Authentication authentication, Model model) {
        Account account = accounts.findWithMember(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        model.addAttribute("account", account);
        // 거래 버튼을 보일지만 정한다. 조회를 막지는 않는다.
        model.addAttribute("mine", isOwner(account, authentication));
        model.addAttribute("entries", transactions.search(id, keyword));
        model.addAttribute("keyword", keyword);
        return "account";
    }

    @GetMapping("/accounts/{id}/manage")
    public String manage(@PathVariable long id, Authentication authentication, Model model) {
        model.addAttribute("account", owned(id, authentication));
        return "manage";
    }

    @PostMapping("/accounts/{id}/pin")
    public String changePin(@PathVariable long id, @RequestParam String password, @RequestParam String newPin,
                            @RequestParam String newPinConfirm, Authentication authentication,
                            RedirectAttributes redirect) {
        Account account = owned(id, authentication);
        try {
            if (!newPin.matches("[0-9]{4}")) throw new BankingException("계좌 비밀번호는 숫자 4자리로 입력하세요.");
            if (!newPin.equals(newPinConfirm)) throw new BankingException("새 계좌 비밀번호가 서로 다릅니다.");
            accountService.changePin(authentication.getName(), account.getAccountNumber(), password, newPin);
            redirect.addFlashAttribute("notice", "계좌 비밀번호를 바꿨습니다.");
        } catch (BankingException exception) {
            redirect.addFlashAttribute("pinError", exception.getMessage());
        }
        return "redirect:/accounts/" + id + "/manage";
    }

    @PostMapping("/accounts/{id}/close")
    public String close(@PathVariable long id, @RequestParam String password, Authentication authentication,
                        RedirectAttributes redirect) {
        Account account = owned(id, authentication);
        try {
            accountService.close(authentication.getName(), account.getAccountNumber(), password);
            return "redirect:/?closed";
        } catch (BankingException exception) {
            redirect.addFlashAttribute("closeError", exception.getMessage());
            return "redirect:/accounts/" + id + "/manage";
        }
    }

    @GetMapping("/admin/accounts")
    public String all(Model model) {
        model.addAttribute("accounts", accounts.findAllWithMember());
        return "accounts";
    }

    private Account owned(long id, Authentication authentication) {
        return accounts.findWithMember(id)
                .filter(account -> isOwner(account, authentication) && !account.isClosed())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private static boolean isOwner(Account account, Authentication authentication) {
        return account.getMember().getLoginId().equals(authentication.getName());
    }
}
