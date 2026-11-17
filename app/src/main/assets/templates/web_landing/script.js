document.getElementById('year').textContent = new Date().getFullYear();

var menu = document.getElementById('menu');
document.getElementById('menuBtn').addEventListener('click', function () {
    menu.classList.toggle('open');
});
menu.addEventListener('click', function () {
    menu.classList.remove('open');
});

document.getElementById('form').addEventListener('submit', function (e) {
    e.preventDefault();
    document.getElementById('thanks').hidden = false;
    this.reset();
});
