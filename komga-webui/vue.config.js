const {version: pdfjsVersion} = require('pdfjs-dist/package.json')

// vue.config.js
module.exports = {
  // with './' the dev server cannot load any arbitrary path
  // with '/' the prod build generates some url(/fonts…) calls in the css chunks, which doesn't work with a servlet context path
  publicPath: process.env.NODE_ENV === 'production' ? './' : '/',

  pluginOptions: {
    i18n: {
      locale: 'en',
      fallbackLocale: 'en',
      localeDir: 'locales',
      enableInSFC: false,
    },
  },

  devServer: {
    allowedHosts: 'all',
    client: {
      webSocketURL: 'ws://0.0.0.0:8081/ws',
    },
  },

  chainWebpack(config) {
    if (config.plugins.has('copy')) {
      config.plugin('copy').tap(([options]) => {
        for (const folder of ['cmaps', 'standard_fonts', 'wasm']) {
          options.patterns.push({from: `node_modules/pdfjs-dist/${folder}`, to: `js/pdfjs/${pdfjsVersion}/${folder}`})
        }
        return [options]
      })
    }
  },

  // custom rule for readium and r2d2bc css that needs to be made available, but untouched
  configureWebpack: {
    module: {
      rules: [
        {
          test: /pdf\.worker\.min\.mjs$/,
          type: 'asset/resource',
          generator: {filename: 'js/pdf-worker.[contenthash].mjs'},
        },
        {
          test: [
            /readium\/.*\.css.resource$/,
            /r2d2bc\/.*\.css.resource$/,
          ],
          type: 'asset/resource',
          generator: {
            filename: 'css/[hash].css[query]',
          },
        },
      ],
    },
  },
}
