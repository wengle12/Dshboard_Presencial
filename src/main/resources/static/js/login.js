/* Mostrar/ocultar a senha na tela de acesso. */
(function () {
  "use strict";

  var botao = document.getElementById("olho");
  var campo = document.getElementById("senha");
  if (!botao || !campo) return;

  botao.addEventListener("click", function () {
    var visivel = campo.type === "text";
    campo.type = visivel ? "password" : "text";
    botao.classList.toggle("ativo", !visivel);
    botao.setAttribute("aria-pressed", String(!visivel));
    botao.setAttribute("aria-label", visivel ? "Mostrar senha" : "Ocultar senha");
    campo.focus();
  });
})();
