// Everything works without this file, except showing a password and copying.
document.addEventListener('click', async (event) => {
  const button = event.target.closest('button');
  if (button?.dataset.show) {
    const field = document.getElementById(button.getAttribute('aria-controls'));
    const hidden = field.type === 'password';
    field.type = hidden ? 'text' : 'password';
    button.textContent = hidden ? button.dataset.hide : button.dataset.show;
  }
  if (button?.dataset.copy) {
    await navigator.clipboard.writeText(document.getElementById(button.dataset.copy).textContent);
    const before = button.textContent;
    button.textContent = button.dataset.done;
    setTimeout(() => { button.textContent = before; }, 2000);
  }
});
