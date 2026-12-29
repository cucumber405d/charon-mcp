# Цвета кода: стиль GitHub без красной заливки там, где Rouge не узнал слово.
require 'rouge'

class CharonStyle < Rouge::Themes::Github
  name 'charon'
  style Rouge::Token::Tokens::Error, fg: '#24292f'
end
