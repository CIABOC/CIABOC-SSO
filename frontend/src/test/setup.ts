import { cleanup } from '@testing-library/react'
import { afterEach, expect } from 'vitest'

// The test browser (jsdom) knows <dialog> but cannot open it as a pop-up. Open and closed is all the tests need.
HTMLDialogElement.prototype.showModal = function () {
  this.open = true
}
HTMLDialogElement.prototype.close = function () {
  this.open = false
}

afterEach(() => {
  // Works in jsdom, but in a real browser submitting a form inside another form reloads the page.
  const formInForm = document.querySelector('form form')
  cleanup()
  expect(formInForm).toBeNull()
})
