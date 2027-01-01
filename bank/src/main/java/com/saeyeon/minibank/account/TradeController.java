package com.saeyeon.minibank.account;

import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** 입금, 출금, 송금. 처리한 뒤에는 완료 화면으로 redirect해 새로고침으로 거래가 반복되지 않게 한다. */
@Controller
public class TradeController {
    /** 완료 화면에 한 번만 보여 줄 내용. */
    public record Receipt(String title, long amount, String account, String recipient, long balance) {}

    private final AccountService accountService;
    private final AccountRepository accounts;

    public TradeController(AccountService accountService, AccountRepository accounts) {
        this.accountService = accountService;
        this.accounts = accounts;
    }

    @GetMapping("/deposit")
    public String depositForm(@ModelAttribute("form") CashForm form, Authentication authentication, Model model) {
        return cashPage(true, authentication, model);
    }

    @PostMapping("/deposit")
    public String deposit(@Valid @ModelAttribute("form") CashForm form, BindingResult errors,
                          Authentication authentication, Model model, RedirectAttributes redirect) {
        return cash(true, form, errors, authentication, model, redirect);
    }

    @GetMapping("/withdraw")
    public String withdrawForm(@ModelAttribute("form") CashForm form, Authentication authentication, Model model) {
        return cashPage(false, authentication, model);
    }

    @PostMapping("/withdraw")
    public String withdraw(@Valid @ModelAttribute("form") CashForm form, BindingResult errors,
                           Authentication authentication, Model model, RedirectAttributes redirect) {
        return cash(false, form, errors, authentication, model, redirect);
    }

    private String cash(boolean deposit, CashForm form, BindingResult errors, Authentication authentication,
                        Model model, RedirectAttributes redirect) {
        if (!errors.hasErrors()) {
            try {
                String loginId = authentication.getName();
                long balance = deposit
                        ? accountService.deposit(loginId, form.getAccount(), form.getAmount(), form.getPin())
                        : accountService.withdraw(loginId, form.getAccount(), form.getAmount(), form.getPin());
                return done(redirect, new Receipt(deposit ? "입금" : "출금", form.getAmount(), form.getAccount(), null, balance));
            } catch (BankingException exception) {
                errors.reject("cash", exception.getMessage());
            }
        }
        return cashPage(deposit, authentication, model);
    }

    private String cashPage(boolean deposit, Authentication authentication, Model model) {
        model.addAttribute("deposit", deposit);
        addMyAccounts(authentication, model);
        return "cash";
    }

    @GetMapping("/transfer")
    public String transferForm(@ModelAttribute("form") TransferForm form, Authentication authentication, Model model) {
        addMyAccounts(authentication, model);
        return "transfer";
    }

    /** 1단계: 받는 사람 이름을 보여 주고 계좌 비밀번호를 묻는다. 아직 돈은 움직이지 않는다. */
    @PostMapping("/transfer/confirm")
    public String confirm(@Valid @ModelAttribute("form") TransferForm form, BindingResult errors,
                          Authentication authentication, Model model) {
        return confirmPage(form, errors, authentication, model);
    }

    /** 2단계: 실제 송금. 1단계를 거쳤다고 믿지 않고 입력값을 다시 검사한다. */
    @PostMapping("/transfer")
    public String transfer(@Valid @ModelAttribute("form") TransferForm form, BindingResult errors,
                           Authentication authentication, Model model, RedirectAttributes redirect) {
        if (!errors.hasErrors()) {
            try {
                String to = form.getToAccount().strip();
                String recipient = accountService.recipient(form.getFromAccount(), to).getMember().getName();
                long balance = accountService.transfer(
                        form.getFromAccount(), to, form.getAmount(), form.getMemo(), form.getPin());
                return done(redirect, new Receipt("송금", form.getAmount(), form.getFromAccount(),
                        recipient + " (" + to + ")", balance));
            } catch (BankingException exception) {
                errors.reject("transfer", exception.getMessage());
            }
        }
        return confirmPage(form, errors, authentication, model);
    }

    private String confirmPage(TransferForm form, BindingResult errors, Authentication authentication, Model model) {
        if (!errors.hasFieldErrors()) {
            try {
                model.addAttribute("recipient",
                        accountService.recipient(form.getFromAccount(), form.getToAccount().strip()).getMember().getName());
                return "transfer-confirm";
            } catch (BankingException exception) {
                if (!errors.hasGlobalErrors()) errors.reject("transfer", exception.getMessage());
            }
        }
        addMyAccounts(authentication, model);
        return "transfer";
    }

    private String done(RedirectAttributes redirect, Receipt receipt) {
        redirect.addFlashAttribute("receipt", receipt);
        return "redirect:/receipt";
    }

    @GetMapping("/receipt")
    public String receipt(Model model) {
        return model.containsAttribute("receipt") ? "receipt" : "redirect:/";
    }

    private void addMyAccounts(Authentication authentication, Model model) {
        model.addAttribute("accounts", accounts.findByMemberLoginIdAndClosedAtIsNullOrderById(authentication.getName()));
    }
}
