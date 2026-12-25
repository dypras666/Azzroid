//! Stacks for the app's threads. A thread that has to wait in the middle of a native call keeps its place on a stack of
//! its own, so the other threads and the screen go on. Only one of them runs at any time: they hand over to each other.
use crate::vm::{Vm, R};
use corosensei::{stack::DefaultStack, Coroutine, CoroutineResult, Yielder};

pub enum Said {
    /// The thread's turn is over, and nothing of it is left on the stack.
    Over(R),
    /// The thread waits in the middle of a native call. The address travels along so that the compiler knows that the
    /// machine changes meanwhile.
    Parked(*mut Vm),
}
pub type Way = Yielder<*mut Vm, Said>;

pub struct Fiber(Coroutine<*mut Vm, Said, ()>);

impl Fiber {
    /// Address space only: Linux and macOS give the memory page by page when it is first used. There may be no room left.
    pub fn new() -> Option<Fiber> {
        let stack = DefaultStack::new(crate::host::STACK).ok()?;
        Some(Fiber(Coroutine::with_stack(stack, |way: &Way, mut vm: *mut Vm| loop {
            // SAFETY: `resume` was given this machine, and does nothing with it until this fiber hands over again.
            let r = { let vm = unsafe { &mut *vm }; vm.way = way; vm.turn_here() };
            vm = way.suspend(Said::Over(r));
        })))
    }
    /// Let the machine's current thread go on here, until it has to wait or its turn is over.
    pub fn resume(&mut self, vm: &mut Vm) -> Said {
        match self.0.resume(vm) { CoroutineResult::Yield(s) => s, CoroutineResult::Return(()) => unreachable!("a fiber has no end") }
    }
}
impl Drop for Fiber {
    fn drop(&mut self) {
        // SAFETY: what is still on the stack are plain owners of memory. It is lost, which only happens when an app is
        // closed while one of its threads waits. Unwinding would run code on a machine that is half gone.
        unsafe { self.0.force_reset() }
    }
}
