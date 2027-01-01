package com.saeyeon.minibank.member;

import com.saeyeon.minibank.account.Account;
import com.saeyeon.minibank.account.AccountRepository;
import com.saeyeon.minibank.account.TransactionRepository;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;

import java.util.List;

@Controller
public class MemberController {
    private final MemberService memberService;
    private final MemberRepository members;
    private final AccountRepository accounts;
    private final TransactionRepository transactions;

    public MemberController(MemberService memberService, MemberRepository members, AccountRepository accounts,
                            TransactionRepository transactions) {
        this.memberService = memberService;
        this.members = members;
        this.accounts = accounts;
        this.transactions = transactions;
    }

    @GetMapping("/")
    public String home(Authentication authentication, Model model) {
        List<Account> mine = accounts.findByMemberLoginIdAndClosedAtIsNullOrderById(authentication.getName());
        model.addAttribute("accounts", mine);
        model.addAttribute("total", mine.stream().mapToLong(Account::getBalance).sum());
        model.addAttribute("entries", transactions.recent(authentication.getName()));
        return "home";
    }

    @GetMapping("/login")
    public String login() {
        return "login";
    }

    @GetMapping("/signup")
    public String signupForm(@ModelAttribute("form") SignupForm form) {
        return "signup";
    }

    @PostMapping("/signup")
    public String signUp(@Valid @ModelAttribute("form") SignupForm form, BindingResult errors) {
        if (errors.hasErrors()) return "signup";
        try {
            memberService.signUp(form.getLoginId(), form.getPassword(), form.getName());
        } catch (MemberService.DuplicateLoginIdException exception) {
            errors.rejectValue("loginId", "duplicate", "이미 사용 중인 아이디입니다.");
            return "signup";
        }
        return "redirect:/login?joined";
    }

    @GetMapping("/profile")
    public String profile(@ModelAttribute("form") PasswordForm form) {
        return "profile";
    }

    @PostMapping("/profile/password")
    public String changePassword(@Valid @ModelAttribute("form") PasswordForm form, BindingResult errors,
                                 Authentication authentication) {
        if (!errors.hasFieldErrors("confirm") && !form.getNewPassword().equals(form.getConfirm())) {
            errors.rejectValue("confirm", "mismatch", "새 비밀번호가 서로 다릅니다.");
        }
        if (!memberService.passwordMatches(authentication.getName(), form.getPassword())) {
            errors.rejectValue("password", "wrong", "현재 비밀번호가 올바르지 않습니다.");
        }
        if (errors.hasErrors()) return "profile";
        memberService.changePassword(authentication.getName(), form.getNewPassword());
        return "redirect:/profile?changed";
    }

    /** 상담원에게는 고객만 보여 준다. */
    @GetMapping("/counselor/customers")
    public String customers(Model model) {
        model.addAttribute("title", "고객 목록");
        model.addAttribute("members", members.findByRoleOrderById(Role.CUSTOMER));
        return "members";
    }

    @GetMapping("/admin/members")
    public String members(Model model) {
        model.addAttribute("title", "전체 회원");
        model.addAttribute("members", members.findAllByOrderById());
        return "members";
    }
}
