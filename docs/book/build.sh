#!/usr/bin/env bash
# Собирает книгу: docs/book/build.sh. Нужны git, Ruby с Bundler и Java.
set -euo pipefail
cd "$(dirname "$0")"

revision=$(sed -n 's/^:source-revision: *//p' book.adoc)
sources=build/source
rm -rf "$sources" build/images
mkdir -p "$sources"

# Фрагменты кода берутся из той версии проекта, на которую ведут ссылки
git rev-parse -q --verify "$revision^{commit}" > /dev/null || git fetch -q --depth 1 origin tag "$revision" 2> /dev/null \
  || git fetch -q --depth 1 origin "$revision"
git -C "$(git rev-parse --show-toplevel)" archive "$revision" | tar -x -C "$sources"

export BUNDLE_PATH=build/gems BUNDLE_SILENCE_ROOT_WARNING=1
bundle check > /dev/null 2>&1 || bundle install --quiet

# PlantUML измеряет текст теми же шрифтами, которыми он печатается в книге
fonts=$(bundle show asciidoctor-pdf)/data/fonts
plantuml=$(find "$(bundle show asciidoctor-diagram-plantuml)" -name 'plantuml-lgpl-*.jar')
cat > build/fonts.conf << EOF
<?xml version="1.0"?>
<!DOCTYPE fontconfig SYSTEM "fonts.dtd">
<fontconfig><include ignore_missing="yes">/etc/fonts/fonts.conf</include><dir>$fonts</dir></fontconfig>
EOF
export FONTCONFIG_FILE=$PWD/build/fonts.conf
java -Djava.awt.headless=true -jar "$plantuml" -failfast2 -Playout=smetana -config diagrams/style.config \
  -tsvg -o "$PWD/build/images" diagrams/*.puml

bundle exec asciidoctor-pdf --failure-level=WARN -r ./lib/snippet.rb -r ./lib/numref.rb -r ./lib/code_style.rb \
  -o build/charon-book.pdf book.adoc
echo "docs/book/build/charon-book.pdf"
