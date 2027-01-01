// 금액 버튼과 읽기 쉬운 금액 표시. 없어도 모든 기능은 동작한다.
document.querySelectorAll('input.amount').forEach(input => {
    const text = document.createElement('p');
    text.className = 'hint';
    const show = () => { text.textContent = input.value > 0 ? Number(input.value).toLocaleString('ko-KR') + '원' : ''; };

    const quick = document.createElement('div');
    quick.className = 'quick';
    [[10000, '+1만'], [50000, '+5만'], [100000, '+10만'], [1000000, '+100만']].forEach(([value, label]) => {
        const button = document.createElement('button');
        button.type = 'button';
        button.textContent = label;
        button.addEventListener('click', () => { input.value = Number(input.value) + value; show(); });
        quick.append(button);
    });
    input.closest('label').after(quick, text);
    input.addEventListener('input', show);
    show();
});

// 버튼을 두 번 눌러 거래가 두 번 되는 실수를 줄인다. 서버에서 막는 것은 아니다.
document.querySelectorAll('form[method="post"]').forEach(form => form.addEventListener('submit', () => {
    form.querySelectorAll('button:not([type="button"])').forEach(button => { button.disabled = true; });
}));
// 뒤로 가기로 돌아왔을 때 버튼을 다시 켠다.
window.addEventListener('pageshow', event => {
    if (event.persisted) document.querySelectorAll('button').forEach(button => { button.disabled = false; });
});
