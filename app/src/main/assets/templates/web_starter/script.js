var count = 0;
var btn = document.getElementById('btn');

btn.addEventListener('click', function () {
    count++;
    btn.textContent = 'Clicked ' + count + (count === 1 ? ' time' : ' times');
});
